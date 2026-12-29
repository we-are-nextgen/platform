package org.ngplatform.repo.infrastructure.github;

import java.time.Duration;
import java.time.Instant;

/**
 * The hour a request counts in, and the wait once an installation has spent its requests for that hour. GitHub's
 * installation limit is hourly too; its own 403/429 answers block an installation until GitHub's reset.
 */
record HourlyWindow(long hour) {

    static HourlyWindow at(Instant now) {
        return new HourlyWindow(Math.floorDiv(now.getEpochSecond(), 3600));
    }

    Instant end() {
        return Instant.ofEpochSecond((hour + 1) * 3600);
    }

    /** Zero while the count is within the limit, else the time until the next hour starts. */
    Duration wait(long count, int limit, Instant now) {
        if (count <= limit) {
            return Duration.ZERO;
        }
        Duration left = Duration.between(now, end());
        return left.isNegative() ? Duration.ZERO : left;
    }
}
