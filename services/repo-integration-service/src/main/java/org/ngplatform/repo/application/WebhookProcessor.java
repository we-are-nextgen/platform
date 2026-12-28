package org.ngplatform.repo.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;
import org.ngplatform.repo.application.port.WebhookDeliveries;
import org.ngplatform.repo.application.port.WebhookDeliveries.Delivery;
import org.ngplatform.repo.domain.EvidenceKind;
import org.ngplatform.repo.domain.WebhookOutcome;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Applies stored deliveries (LLD 23.5). Each delivery runs in its own transaction under a row lock, so several
 * replicas can run this at once and a failure touches only its own delivery. A failed delivery is tried again
 * later, with a longer wait each time, and is marked FAILED after the configured attempts.
 */
@ApplicationScoped
public class WebhookProcessor {

    private static final Logger LOG = Logger.getLogger(WebhookProcessor.class);
    private static final int MAX_ERROR_LENGTH = 500;

    private final WebhookDeliveries deliveries;
    private final InstallationService installations;
    private final LinkingService linking;
    private final EvidenceFetching evidence;
    private final ObjectMapper mapper;
    private final RepoConfig config;
    private final Clock clock = Clock.systemUTC();

    @Inject
    public WebhookProcessor(WebhookDeliveries deliveries, InstallationService installations, LinkingService linking,
                            EvidenceFetching evidence, ObjectMapper mapper, RepoConfig config) {
        this.deliveries = deliveries;
        this.installations = installations;
        this.linking = linking;
        this.evidence = evidence;
        this.mapper = mapper;
        this.config = config;
    }

    /** Processes the deliveries that are due; returns how many were looked at. */
    public int processDue() {
        List<String> due = QuarkusTransaction.requiringNew()
                .call(() -> deliveries.due(now(), config.webhooks().batchSize()));
        due.forEach(this::processOne);
        return due.size();
    }

    /** Drops payloads older than the retention period (LLD 23.5: kept 7 days). */
    public int dropOldPayloads() {
        return QuarkusTransaction.requiringNew()
                .call(() -> deliveries.dropPayloadsBefore(now().minus(config.webhooks().payloadRetention())));
    }

    private void processOne(String deliveryId) {
        try {
            QuarkusTransaction.requiringNew().run(() -> deliveries.lock(deliveryId)
                    .ifPresent(d -> deliveries.finish(deliveryId, apply(d), now())));
        } catch (RuntimeException e) {
            LOG.warnf(e, "Webhook delivery %s failed", deliveryId);
            QuarkusTransaction.requiringNew().run(() -> failed(deliveryId, e));
        }
    }

    private void failed(String deliveryId, RuntimeException e) {
        deliveries.lock(deliveryId).ifPresent(d -> {
            int attempts = d.attempts() + 1;
            String error = truncate(e.getClass().getSimpleName() + ": " + e.getMessage());
            deliveries.retryLater(deliveryId, error, now().plus(config.webhooks().retryDelay().multipliedBy(attempts)));
            if (attempts >= config.webhooks().maxAttempts()) {
                deliveries.finish(deliveryId, WebhookOutcome.FAILED, now());
            }
        });
    }

    private WebhookOutcome apply(Delivery d) {
        if (d.payload() == null) {
            // the payload was dropped before the delivery could be applied
            return WebhookOutcome.FAILED;
        }
        JsonNode payload = parse(d.payload());
        return switch (d.event()) {
            case "installation" -> installation(d.action(), payload);
            case "installation_repositories" -> installationRepositories(d.action(), payload);
            case "pull_request" -> pullRequest(d.action(), payload);
            case "pull_request_review" -> review(d.action(), payload);
            case "push" -> push(payload);
            // ping and anything else needs no action
            default -> WebhookOutcome.IGNORED;
        };
    }

    private WebhookOutcome installation(String action, JsonNode payload) {
        JsonNode installation = required(payload, "installation");
        JsonNode account = required(installation, "account");
        JsonNode sender = payload.path("sender");
        long id = required(installation, "id").asLong();
        WebhookOutcome outcome = installations.fromWebhook(action, id, required(account, "login").asText(),
                required(account, "type").asText(), sender.hasNonNull("id") ? sender.get("id").asLong() : null);
        if ("deleted".equals(action)) {
            // the App is gone from the account: every repository it gave access to is lost
            linking.accessLost(id, null);
        }
        return outcome;
    }

    private WebhookOutcome installationRepositories(String action, JsonNode payload) {
        if (!"removed".equals(action)) {
            // added repositories become available to link; nothing to keep
            return WebhookOutcome.IGNORED;
        }
        long id = required(required(payload, "installation"), "id").asLong();
        List<Long> removed = new java.util.ArrayList<>();
        payload.path("repositories_removed").forEach(r -> removed.add(required(r, "id").asLong()));
        if (!removed.isEmpty()) {
            linking.accessLost(id, removed);
        }
        return WebhookOutcome.PROCESSED;
    }

    // ---- evidence (LLD 23.5): the webhook only says which item changed; the item is read from GitHub again

    /** A merged pull request. */
    private WebhookOutcome pullRequest(String action, JsonNode payload) {
        JsonNode pr = required(payload, "pull_request");
        if (!"closed".equals(action) || !pr.path("merged").asBoolean()) {
            return WebhookOutcome.IGNORED;
        }
        return refetch(payload, EvidenceKind.PULL_REQUEST, List.of(required(pr, "number").asText()));
    }

    /** A submitted review, as {pull request number}/{review ID}. */
    private WebhookOutcome review(String action, JsonNode payload) {
        if (!"submitted".equals(action)) {
            return WebhookOutcome.IGNORED;
        }
        String ref = required(required(payload, "pull_request"), "number").asText() + "/"
                + required(required(payload, "review"), "id").asText();
        return refetch(payload, EvidenceKind.REVIEW, List.of(ref));
    }

    /** Commits pushed to the default branch; pushes to other branches and deleted branches are ignored. */
    private WebhookOutcome push(JsonNode payload) {
        JsonNode repository = required(payload, "repository");
        String defaultBranch = repository.path("default_branch").asText(null);
        if (defaultBranch == null || !("refs/heads/" + defaultBranch).equals(payload.path("ref").asText())
                || payload.path("deleted").asBoolean()) {
            return WebhookOutcome.IGNORED;
        }
        List<String> shas = new java.util.ArrayList<>();
        for (JsonNode commit : payload.path("commits")) {
            if (shas.size() >= config.evidence().pushCommitLimit()) {
                break;
            }
            if (commit.hasNonNull("id")) {
                shas.add(commit.get("id").asText());
            }
        }
        return shas.isEmpty() ? WebhookOutcome.IGNORED : refetch(payload, EvidenceKind.COMMIT, shas);
    }

    private WebhookOutcome refetch(JsonNode payload, EvidenceKind kind, List<String> refs) {
        long installation = required(required(payload, "installation"), "id").asLong();
        long repository = required(required(payload, "repository"), "id").asLong();
        return evidence.fromWebhook(installation, repository, kind, refs)
                ? WebhookOutcome.PROCESSED : WebhookOutcome.IGNORED;
    }

    private JsonNode parse(String payload) {
        try {
            return mapper.readTree(payload);
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException("The payload is not JSON", e);
        }
    }

    private static JsonNode required(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            throw new IllegalArgumentException("The payload has no " + field);
        }
        return value;
    }

    private static String truncate(String s) {
        return s.length() <= MAX_ERROR_LENGTH ? s : s.substring(0, MAX_ERROR_LENGTH);
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }
}
