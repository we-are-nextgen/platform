package org.ngplatform.repo.infrastructure.github;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.PlatformException;
import org.ngplatform.repo.application.RepoConfig;
import org.ngplatform.repo.application.port.GitHub;
import org.ngplatform.repo.domain.AccountSignals;
import org.ngplatform.repo.domain.EvidenceReference;
import org.ngplatform.repo.domain.EvidenceState;
import org.ngplatform.repo.domain.RepoErrors;
import org.ngplatform.repo.domain.RepositoryInfo;
import org.ngplatform.repo.domain.RepositoryItem;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * GitHub through the App (LLD 23.5).
 * <ul>
 * <li>Installation tokens are minted from the App's JWT when needed and kept in {@code repo.installation-token}
 * (Caffeine, 50 minutes; GitHub's tokens live 60). They are never stored or logged. A token GitHub refuses (401)
 * is dropped and minted again once.</li>
 * <li>Every request takes from the installation's {@link RequestBudget}, shared by all replicas in Redis. A 429, or a 403 that carries
 * {@code Retry-After} or an exhausted {@code X-RateLimit-Remaining}, blocks the installation until GitHub's time
 * and answers PROVIDER_RATE_LIMITED with that wait.</li>
 * <li>5xx answers, timeouts and connection failures answer PROVIDER_UNAVAILABLE.</li>
 * </ul>
 */
@ApplicationScoped
public class RestGitHub implements GitHub {

    private static final Logger LOG = Logger.getLogger(RestGitHub.class);
    private static final long DEFAULT_RATE_LIMIT_WAIT_SECONDS = 60;

    private final GitHubApiClient api;
    private final ObjectMapper mapper;
    private final RepoConfig config;
    private final RequestBudget budget;
    private final Cache<Long, String> tokens;
    private final Clock clock = Clock.systemUTC();
    private volatile GitHubAppJwt jwt;

    @Inject
    public RestGitHub(@RestClient GitHubApiClient api, ObjectMapper mapper, RepoConfig config, RequestBudget budget) {
        this.api = api;
        this.mapper = mapper;
        this.config = config;
        this.budget = budget;
        var cache = config.cache().installationToken();
        this.tokens = Caffeine.newBuilder().expireAfterWrite(cache.expireAfterWrite())
                .maximumSize(cache.maximumSize()).build();
    }

    @Override
    public RepositoryPage installationRepositories(long installationId, int page, int perPage) {
        String token = token(installationId).orElseThrow(() -> Errors.notFound(RepoErrors.INSTALLATION_NOT_FOUND,
                "GitHub no longer knows installation %d", installationId));
        JsonNode body = json(withToken(installationId, token, t -> api.installationRepositories(t, perPage, page)),
                Response.Status.OK);
        List<RepositoryInfo> items = new ArrayList<>();
        body.path("repositories").forEach(r -> items.add(info(r)));
        long total = body.path("total_count").asLong(items.size());
        return new RepositoryPage(items, (long) page * perPage < total);
    }

    @Override
    public Optional<RepositoryInfo> repository(long installationId, long repositoryId) {
        Optional<String> token = token(installationId);
        if (token.isEmpty()) {
            return Optional.empty();
        }
        Response response = withToken(installationId, token.get(), t -> api.repository(t, repositoryId));
        int status = response.getStatus();
        if (status == 403 || status == 404) {
            response.close();
            return Optional.empty();
        }
        return Optional.of(info(json(response, Response.Status.OK)));
    }

    @Override
    public Optional<RepositoryItem> item(long installationId, long repositoryId, EvidenceReference ref) {
        Optional<String> token = token(installationId);
        if (token.isEmpty()) {
            return Optional.empty();
        }
        Function<String, Response> call = switch (ref.kind()) {
            case PULL_REQUEST -> t -> api.pullRequest(t, repositoryId, ref.number());
            case REVIEW -> t -> api.review(t, repositoryId, ref.number(), ref.reviewId());
            case COMMIT -> t -> api.commit(t, repositoryId, ref.sha());
            case COMMIT_RANGE -> t -> api.compare(t, repositoryId, ref.externalId());
            case ISSUE -> t -> api.issue(t, repositoryId, ref.number());
        };
        Optional<JsonNode> body = found(withToken(installationId, token.get(), call));
        return body.flatMap(b -> switch (ref.kind()) {
            case PULL_REQUEST -> Optional.of(pullRequest(b));
            case REVIEW -> Optional.of(review(b));
            case COMMIT -> Optional.of(new RepositoryItem(EvidenceState.COMMITTED, accountId(b.path("author")),
                    login(b.path("author")), b.path("html_url").asText(), b.path("sha").asText()));
            case COMMIT_RANGE -> range(b);
            case ISSUE -> issue(b);
        });
    }

    @Override
    public Optional<AccountSignals> account(long installationId, long accountId) {
        // an installation GitHub no longer knows cannot answer: that says nothing about the account
        String token = token(installationId).orElseThrow(this::unavailable);
        Response response = withToken(installationId, token, t -> api.user(t, accountId));
        if (response.getStatus() == 404) {
            response.close();
            return Optional.empty();
        }
        JsonNode b = json(response, Response.Status.OK);
        OffsetDateTime created = null;
        try {
            created = b.hasNonNull("created_at") ? OffsetDateTime.parse(b.get("created_at").asText()) : null;
        } catch (java.time.format.DateTimeParseException e) {
            LOG.debugf("GitHub gave no readable creation time for account %d", accountId);
        }
        return Optional.of(new AccountSignals(b.path("id").asLong(accountId), b.path("login").asText(), created, false,
                b.path("public_repos").asInt(), OffsetDateTime.now(clock)));
    }

    // ---- items: only state, author, page and revision are read; never titles or content

    private static RepositoryItem pullRequest(JsonNode b) {
        EvidenceState state = b.path("merged").asBoolean() || b.hasNonNull("merged_at") ? EvidenceState.MERGED
                : "closed".equals(b.path("state").asText()) ? EvidenceState.CLOSED : EvidenceState.OPEN;
        return new RepositoryItem(state, accountId(b.path("user")), login(b.path("user")), b.path("html_url").asText(),
                b.path("head").path("sha").asText() + "/" + state);
    }

    /** APPROVED stays APPROVED; a dismissed review is CLOSED; commented or changes requested are OPEN. */
    private static RepositoryItem review(JsonNode b) {
        String reviewState = b.path("state").asText();
        EvidenceState state = switch (reviewState) {
            case "APPROVED" -> EvidenceState.APPROVED;
            case "DISMISSED" -> EvidenceState.CLOSED;
            default -> EvidenceState.OPEN;
        };
        return new RepositoryItem(state, accountId(b.path("user")), login(b.path("user")), b.path("html_url").asText(),
                b.path("commit_id").asText() + "/" + reviewState);
    }

    /**
     * A range is one fact. The author is named only when GitHub listed every commit of the range and all have the
     * same account; a range with no commits is not found.
     */
    private static Optional<RepositoryItem> range(JsonNode b) {
        JsonNode commits = b.path("commits");
        if (!commits.isArray() || commits.isEmpty()) {
            return Optional.empty();
        }
        Long author = accountId(commits.get(0).path("author"));
        String login = login(commits.get(0).path("author"));
        boolean complete = b.path("total_commits").asInt(commits.size()) == commits.size();
        for (JsonNode c : commits) {
            Long id = accountId(c.path("author"));
            if (!complete || id == null || !id.equals(author)) {
                author = null;
                break;
            }
        }
        String head = commits.get(commits.size() - 1).path("sha").asText();
        return Optional.of(new RepositoryItem(EvidenceState.COMMITTED, author, author == null ? null : login,
                b.path("html_url").asText(), head + "/" + b.path("total_commits").asInt()));
    }

    /** An issue number that belongs to a pull request is not an issue. */
    private static Optional<RepositoryItem> issue(JsonNode b) {
        if (b.has("pull_request")) {
            return Optional.empty();
        }
        EvidenceState state = "closed".equals(b.path("state").asText()) ? EvidenceState.CLOSED : EvidenceState.OPEN;
        return Optional.of(new RepositoryItem(state, accountId(b.path("user")), login(b.path("user")),
                b.path("html_url").asText(), state + "/" + b.path("state_reason").asText("")));
    }

    private static Long accountId(JsonNode account) {
        return account.hasNonNull("id") ? account.get("id").asLong() : null;
    }

    private static String login(JsonNode account) {
        return account.hasNonNull("login") ? account.get("login").asText() : null;
    }

    /** The body of a 200; empty for the answers GitHub gives when it does not show the item to the installation. */
    private Optional<JsonNode> found(Response response) {
        int status = response.getStatus();
        if (status == 403 || status == 404 || status == 410 || status == 422) {
            response.close();
            return Optional.empty();
        }
        return Optional.of(json(response, Response.Status.OK));
    }

    // ---- tokens

    /** The installation's token, or empty when GitHub no longer knows the installation. */
    private Optional<String> token(long installationId) {
        String cached = tokens.getIfPresent(installationId);
        if (cached != null) {
            return Optional.of(cached);
        }
        Response response = send(installationId,
                () -> api.createInstallationToken(installationId, "Bearer " + appJwt().create()));
        int status = response.getStatus();
        if (status == 404) {
            response.close();
            return Optional.empty();
        }
        if (status == 401 || status == 403) {
            response.close();
            // the App's key or ID is wrong, or the installation is suspended: nothing a retry would fix soon
            LOG.errorf("GitHub refused an installation token for installation %d (%d)", installationId, status);
            throw unavailable();
        }
        String token = json(response, Response.Status.CREATED).path("token").asText(null);
        if (token == null) {
            throw unavailable();
        }
        tokens.put(installationId, token);
        return Optional.of(token);
    }

    private Response withToken(long installationId, String token, Function<String, Response> call) {
        Response response = send(installationId, () -> call.apply("Bearer " + token));
        if (response.getStatus() != 401) {
            return response;
        }
        response.close();
        tokens.invalidate(installationId);
        String fresh = token(installationId).orElseThrow(this::unavailable);
        Response retried = send(installationId, () -> call.apply("Bearer " + fresh));
        if (retried.getStatus() == 401) {
            retried.close();
            throw unavailable();
        }
        return retried;
    }

    private GitHubAppJwt appJwt() {
        GitHubAppJwt current = jwt;
        if (current == null) {
            synchronized (this) {
                if (jwt == null) {
                    jwt = new GitHubAppJwt(config.github().appId(),
                            GitHubAppJwt.privateKey(config.github().privateKey()), clock);
                }
                current = jwt;
            }
        }
        return current;
    }

    // ---- requests

    /** Sends one request within the installation's budget; rate limits and outages become platform errors. */
    private Response send(long installationId, Supplier<Response> request) {
        Duration wait = budget.take(installationId);
        if (!wait.isZero()) {
            throw rateLimited(wait);
        }
        Response response;
        try {
            response = request.get();
        } catch (WebApplicationException e) {
            response = e.getResponse();
        } catch (ProcessingException e) {
            LOG.warnf("GitHub could not be reached: %s", e.getMessage());
            throw unavailable();
        }
        if (rateLimited(response)) {
            Duration retryAfter = retryAfter(response);
            response.close();
            budget.blockUntil(installationId, Instant.now(clock).plus(retryAfter));
            throw rateLimited(retryAfter);
        }
        if (response.getStatus() >= 500) {
            LOG.warnf("GitHub answered %d", response.getStatus());
            response.close();
            throw unavailable();
        }
        return response;
    }

    private static boolean rateLimited(Response response) {
        int status = response.getStatus();
        return status == 429 || status == 403 && (response.getHeaderString("Retry-After") != null
                || "0".equals(response.getHeaderString("X-RateLimit-Remaining")));
    }

    private Duration retryAfter(Response response) {
        try {
            String retryAfter = response.getHeaderString("Retry-After");
            if (retryAfter != null) {
                return Duration.ofSeconds(Math.max(1, Long.parseLong(retryAfter.trim())));
            }
            String reset = response.getHeaderString("X-RateLimit-Reset");
            if (reset != null) {
                long seconds = Long.parseLong(reset.trim()) - Instant.now(clock).getEpochSecond();
                return Duration.ofSeconds(Math.max(1, seconds));
            }
        } catch (NumberFormatException e) {
            // GitHub's documented headers are numbers; anything else falls back to the default
        }
        return Duration.ofSeconds(DEFAULT_RATE_LIMIT_WAIT_SECONDS);
    }

    private JsonNode json(Response response, Response.Status expected) {
        try (response) {
            if (response.getStatus() != expected.getStatusCode()) {
                LOG.warnf("GitHub answered %d where %d was expected", response.getStatus(),
                        expected.getStatusCode());
                throw unavailable();
            }
            return mapper.readTree(response.readEntity(String.class));
        } catch (IOException | ProcessingException e) {
            throw unavailable();
        }
    }

    private static RepositoryInfo info(JsonNode r) {
        return new RepositoryInfo(r.path("id").asLong(), r.path("full_name").asText(),
                r.hasNonNull("default_branch") ? r.get("default_branch").asText() : null,
                r.path("private").asBoolean());
    }

    private PlatformException rateLimited(Duration wait) {
        int seconds = (int) Math.min(Integer.MAX_VALUE, Math.max(1, (wait.toMillis() + 999) / 1000));
        return Errors.rateLimited(RepoErrors.PROVIDER_RATE_LIMITED, seconds,
                "GitHub's rate limit for this installation is reached");
    }

    private PlatformException unavailable() {
        return Errors.unavailable(RepoErrors.PROVIDER_UNAVAILABLE,
                (int) config.github().unavailableRetryAfter().toSeconds(), "GitHub could not be reached");
    }
}
