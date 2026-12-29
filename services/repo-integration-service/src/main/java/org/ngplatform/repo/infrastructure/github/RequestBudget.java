package org.ngplatform.repo.infrastructure.github;

import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.value.SetArgs;
import io.quarkus.redis.datasource.value.ValueCommands;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;
import org.ngplatform.repo.application.RepoConfig;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Each installation's GitHub requests per hour, counted in Redis so every replica shares one budget (LLD 23.5,
 * decided 2026-12-29). A block GitHub asks for (403/429 with a reset time) is shared the same way.
 * <p>
 * If Redis cannot be reached, requests go ahead: GitHub's own limits still stop an installation, and evidence and
 * linking keep working.
 */
@ApplicationScoped
public class RequestBudget {

    private static final Logger LOG = Logger.getLogger(RequestBudget.class);
    private static final String COUNT = "repo:github-budget:";
    private static final String BLOCKED = "repo:github-blocked:";

    private final ValueCommands<String, Long> counts;
    private final ValueCommands<String, Long> blocks;
    private final RedisDataSource redis;
    private final int limit;
    private Clock clock = Clock.systemUTC();

    @Inject
    public RequestBudget(RedisDataSource redis, RepoConfig config) {
        if (config.github().requestsPerHour() < 1) {
            throw new IllegalStateException("repo.github.requests-per-hour must be at least 1");
        }
        this.redis = redis;
        this.counts = redis.value(Long.class);
        this.blocks = redis.value(Long.class);
        this.limit = config.github().requestsPerHour();
    }

    /** Takes one request. Returns zero, or the wait before the installation may call GitHub again. */
    public Duration take(long installationId) {
        Instant now = Instant.now(clock);
        try {
            Long blockedUntil = blocks.get(BLOCKED + installationId);
            if (blockedUntil != null && blockedUntil > now.toEpochMilli()) {
                return Duration.ofMillis(blockedUntil - now.toEpochMilli());
            }
            HourlyWindow window = HourlyWindow.at(now);
            String key = COUNT + installationId + ":" + window.hour();
            long count = counts.incr(key);
            if (count == 1) {
                // kept a little longer than the hour, then gone
                redis.key().expire(key, Duration.ofHours(2));
            }
            return window.wait(count, limit, now);
        } catch (RuntimeException e) {
            LOG.warnf("The shared GitHub request budget could not be read; going ahead: %s", e.getMessage());
            return Duration.ZERO;
        }
    }

    /** GitHub said to wait: no requests for this installation, on any replica, before the time. */
    public void blockUntil(long installationId, Instant until) {
        long millis = until.toEpochMilli();
        try {
            Long current = blocks.get(BLOCKED + installationId);
            if (current == null || current < millis) {
                blocks.set(BLOCKED + installationId, millis, new SetArgs().pxAt(until));
            }
        } catch (RuntimeException e) {
            LOG.warnf("The GitHub block could not be shared: %s", e.getMessage());
        }
    }

    /** For tests: the time the budget is counted at. */
    void clock(Clock c) {
        this.clock = c;
    }
}
