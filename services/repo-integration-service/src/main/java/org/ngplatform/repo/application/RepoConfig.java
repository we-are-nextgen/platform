package org.ngplatform.repo.application;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithName;

import java.time.Duration;

/** repo.* configuration; defaults are in application.properties (LLD 23.5, D40). */
@ConfigMapping(prefix = "repo")
public interface RepoConfig {

    Github github();

    Webhooks webhooks();

    Linking linking();

    Evidence evidence();

    Cache cache();

    interface Github {
        /** The secret GitHub signs webhooks with; from Vault in production, never in the repository. */
        @WithName("webhook-secret")
        String webhookSecret();

        /** The GitHub App's ID: the issuer of the App's JWTs. */
        String appId();

        /** The App's private key (PEM, PKCS#1 or PKCS#8); from Vault in production, never in the repository. */
        String privateKey();

        /** Requests an installation may make per hour (GitHub's limit for installations: 5000). */
        int requestsPerHour();

        /** The wait announced when GitHub cannot be reached. */
        java.time.Duration unavailableRetryAfter();

        /** GitHub's web address, for the links of items that could not be read (https://github.com). */
        String webUrl();
    }

    interface Evidence {
        /** How often waiting fetches are processed (a scheduler expression, read by EvidenceJobs). */
        String processInterval();

        /** When finished fetches are deleted (a cron expression, read by EvidenceJobs). */
        String cleanupCron();

        /** Fetches processed per run. */
        int batchSize();

        /** How long a replica holds a fetch while it asks GitHub; another replica takes it over afterwards. */
        Duration lease();

        /** Failed attempts (GitHub down or answering oddly) before a fetch is given up. Rate limits do not count. */
        int maxAttempts();

        /** Wait before the next attempt, multiplied by the number of attempts so far. */
        Duration retryDelay();

        /** How long finished fetches are kept. */
        Duration finishedRetention();

        /** Commits of one push to the default branch that are read; GitHub's payload lists at most 20. */
        int pushCommitLimit();
    }

    interface Linking {
        /** How long after a project is COMPLETED or ABANDONED its repositories are unlinked (LLD 23.5: 30 days). */
        java.time.Duration closedProjectUnlinkAfter();

        /** When the closed-project job runs (a cron expression, read by LinkingJobs). */
        String closedProjectCron();

        /** Repositories unlinked per transaction. */
        int batchSize();
    }

    interface Cache {
        /** repo.installation-token (LLD 23.5: Caffeine, 50 minutes). */
        Local installationToken();

        interface Local {
            java.time.Duration expireAfterWrite();

            long maximumSize();
        }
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
