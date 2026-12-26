package org.ngplatform.repo.application;

import io.quarkus.runtime.Startup;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.FieldError;
import org.ngplatform.repo.application.port.WebhookDeliveries;
import org.ngplatform.repo.domain.RepoErrors;
import org.ngplatform.repo.domain.WebhookSignature;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * {@code POST /webhooks/github} (LLD 23.5): checks the signature over the exact body, stores the delivery once and
 * returns. Nothing else happens on the request, so GitHub gets its answer well within a second; the
 * {@link WebhookProcessor} applies the delivery afterwards.
 */
@ApplicationScoped
@Startup
public class WebhookIntake {

    /** GitHub recommends a long random secret; a short one is refused at start-up. */
    static final int MIN_SECRET_LENGTH = 16;
    private static final int MAX_HEADER_LENGTH = 200;

    private final WebhookDeliveries deliveries;
    private final byte[] secret;
    private final Clock clock;

    @Inject
    public WebhookIntake(WebhookDeliveries deliveries, RepoConfig config) {
        this(deliveries, config.github().webhookSecret(), Clock.systemUTC());
    }

    WebhookIntake(WebhookDeliveries deliveries, String secret, Clock clock) {
        if (secret == null || secret.strip().length() < MIN_SECRET_LENGTH) {
            throw new IllegalStateException("repo.github.webhook-secret must be set, with at least "
                    + MIN_SECRET_LENGTH + " characters");
        }
        this.deliveries = deliveries;
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.clock = clock;
    }

    /**
     * Accepts one delivery. Returns false for a delivery stored before (GitHub retries with the same ID), which is
     * answered like a new one.
     */
    @Transactional
    public boolean receive(String event, String deliveryId, String signature, byte[] body, String action) {
        if (!WebhookSignature.matches(secret, body, signature)) {
            throw new Errors.Builder(RepoErrors.WEBHOOK_SIGNATURE_INVALID, 401)
                    .detail("The webhook signature does not match").build();
        }
        requireHeader("X-GitHub-Event", event);
        requireHeader("X-GitHub-Delivery", deliveryId);
        return deliveries.store(deliveryId, event, action, new String(body, StandardCharsets.UTF_8),
                OffsetDateTime.now(clock));
    }

    private static void requireHeader(String name, String value) {
        if (value == null || value.isBlank() || value.length() > MAX_HEADER_LENGTH) {
            throw Errors.validation(List.of(new FieldError(name, "INVALID", "Missing or too long")));
        }
    }
}
