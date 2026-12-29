package org.ngplatform.repo.infrastructure.github;

import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;
import org.ngplatform.repo.application.RepoConfig;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The budget is shared in Redis (decided 2026-12-29): a second budget stands in for another replica. */
@QuarkusTest
class RequestBudgetTest {

    @Inject
    RedisDataSource redis;

    @Inject
    RepoConfig config;

    @Inject
    RequestBudget budget;

    static long installation() {
        return ThreadLocalRandom.current().nextLong(1_000_000L, Long.MAX_VALUE / 2);
    }

    @Test
    void requestsAreCountedForEveryReplica() {
        long id = installation();
        RequestBudget otherReplica = new RequestBudget(redis, config);
        assertEquals(Duration.ZERO, budget.take(id));
        assertEquals(Duration.ZERO, otherReplica.take(id));
        String key = "repo:github-budget:" + id + ":" + HourlyWindow.at(Instant.now()).hour();
        assertEquals(2L, redis.value(Long.class).get(key));
        assertTrue(redis.key().ttl(key) > 3600, "the count expires after the hour");
    }

    @Test
    void aSpentBudgetMakesEveryReplicaWaitForTheNextHour() {
        long id = installation();
        String key = "repo:github-budget:" + id + ":" + HourlyWindow.at(Instant.now()).hour();
        redis.value(Long.class).set(key, (long) config.github().requestsPerHour());
        Duration wait = new RequestBudget(redis, config).take(id);
        assertTrue(wait.compareTo(Duration.ZERO) > 0 && wait.compareTo(Duration.ofHours(1)) <= 0, wait.toString());
    }

    @Test
    void aBlockFromGitHubHoldsOnEveryReplica() {
        long id = installation();
        budget.blockUntil(id, Instant.now().plusSeconds(120));
        Duration wait = new RequestBudget(redis, config).take(id);
        assertTrue(wait.compareTo(Duration.ofSeconds(100)) > 0, wait.toString());
        // an earlier time does not shorten the block
        budget.blockUntil(id, Instant.now().plusSeconds(5));
        assertTrue(budget.take(id).compareTo(Duration.ofSeconds(100)) > 0);
    }
}
