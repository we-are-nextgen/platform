package org.ngplatform.repo.application;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithName;

import java.time.Duration;

/** repo.* configuration; defaults are in application.properties (LLD 23.5, D40). */
@ConfigMapping(prefix = "repo")
public interface RepoConfig {

    Github github();

    Webhooks webhooks();

    interface Github {
        /** The secret GitHub signs webhooks with; from Vault in production, never in the repository. */
        @WithName("webhook-secret")
        String webhookSecret();
    }

    interface Webhooks {
        /** How often stored deliveries are processed (a scheduler expression, read by WebhookJobs). */
        String processInterval();

        /** When old payloads are dropped (a cron expression, read by WebhookJobs). */
        String cleanupCron();

        /** Deliveries processed per run. */
        int batchSize();

        /** Attempts before a delivery is marked FAILED. */
        int maxAttempts();

        /** Wait before the next attempt, multiplied by the number of attempts so far. */
        Duration retryDelay();

        /** How long payloads are kept; the delivery rows stay for deduplication (LLD 23.5: 7 days). */
        Duration payloadRetention();
    }
}
