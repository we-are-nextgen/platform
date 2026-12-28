package org.ngplatform.repo.infrastructure.github;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A token bucket per installation (LLD 23.5): {@code requestsPerHour} requests an hour, refilled continuously.
 * GitHub's own answers can also block an installation until its limit resets. Per process: with several replicas
 * the sum may exceed the limit, and GitHub's 403/429 answers then block the installation here.
 */
public final class RequestBudget {

    private final double capacity;
    private final double perNano;
    private final Clock clock;
    private final Map<Long, Bucket> buckets = new ConcurrentHashMap<>();

    public RequestBudget(int requestsPerHour, Clock clock) {
        if (requestsPerHour < 1) {
            throw new IllegalStateException("repo.github.requests-per-hour must be at least 1");
        }
        this.capacity = requestsPerHour;
        this.perNano = requestsPerHour / (double) Duration.ofHours(1).toNanos();
        this.clock = clock;
    }

    /** Takes one request. Returns zero, or the wait before the installation may call GitHub again. */
    public Duration take(long installationId) {
        return buckets.computeIfAbsent(installationId, id -> new Bucket()).take(now());
    }

    /** GitHub said to wait: no requests for this installation before the time. */
    public void blockUntil(long installationId, Instant until) {
        buckets.computeIfAbsent(installationId, id -> new Bucket()).blockUntil(until);
    }

    private long now() {
        Instant i = Instant.now(clock);
        return i.getEpochSecond() * 1_000_000_000L + i.getNano();
    }

    private final class Bucket {
        private double tokens = capacity;
        private long updatedAt = Long.MIN_VALUE;
        private long blockedUntil = Long.MIN_VALUE;

        synchronized Duration take(long now) {
            if (now < blockedUntil) {
                return Duration.ofNanos(blockedUntil - now);
            }
            if (updatedAt != Long.MIN_VALUE) {
                tokens = Math.min(capacity, tokens + (now - updatedAt) * perNano);
            }
            updatedAt = now;
            if (tokens >= 1) {
                tokens -= 1;
                return Duration.ZERO;
            }
            return Duration.ofNanos((long) Math.ceil((1 - tokens) / perNano));
        }

        synchronized void blockUntil(Instant until) {
            long at = until.getEpochSecond() * 1_000_000_000L + until.getNano();
            blockedUntil = Math.max(blockedUntil, at);
        }
    }
}
