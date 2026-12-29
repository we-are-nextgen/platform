package org.ngplatform.repo.infrastructure.github;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class HourlyWindowTest {

    static final Instant AT = Instant.parse("2026-12-29T10:15:00Z");

    @Test
    void requestsCountInTheirClockHour() {
        assertEquals(HourlyWindow.at(Instant.parse("2026-12-29T10:00:00Z")), HourlyWindow.at(AT));
        assertNotEquals(HourlyWindow.at(Instant.parse("2026-12-29T11:00:00Z")), HourlyWindow.at(AT));
        assertEquals(Instant.parse("2026-12-29T11:00:00Z"), HourlyWindow.at(AT).end());
    }

    @Test
    void overTheLimitWaitsForTheNextHour() {
        HourlyWindow w = HourlyWindow.at(AT);
        assertEquals(Duration.ZERO, w.wait(5000, 5000, AT));
        assertEquals(Duration.ofMinutes(45), w.wait(5001, 5000, AT));
    }
}
