package org.ngplatform.repo.infrastructure.github;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestBudgetTest {

    /** A clock the test moves. */
    static final class MovingClock extends Clock {
        Instant now = Instant.parse("2026-12-26T12:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void anInstallationSpendsItsHourlyBudgetThenWaits() {
        MovingClock clock = new MovingClock();
        RequestBudget budget = new RequestBudget(3600, clock);
        for (int i = 0; i < 3600; i++) {
            assertEquals(Duration.ZERO, budget.take(1L));
        }
        Duration wait = budget.take(1L);
        assertTrue(wait.compareTo(Duration.ZERO) > 0 && wait.compareTo(Duration.ofSeconds(1)) <= 0, wait.toString());
        clock.now = clock.now.plusSeconds(1);
        assertEquals(Duration.ZERO, budget.take(1L), "one request a second comes back");
        assertEquals(Duration.ZERO, budget.take(2L), "each installation has its own budget");
    }

    @Test
    void gitHubCanBlockAnInstallationUntilItsReset() {
        MovingClock clock = new MovingClock();
        RequestBudget budget = new RequestBudget(5000, clock);
        budget.blockUntil(1L, clock.now.plusSeconds(120));
        assertEquals(Duration.ofSeconds(120), budget.take(1L));
        clock.now = clock.now.plusSeconds(120);
        assertEquals(Duration.ZERO, budget.take(1L));
    }

    @Test
    void aBudgetBelowOneIsRefused() {
        assertThrows(IllegalStateException.class, () -> new RequestBudget(0, Clock.systemUTC()));
    }
}
