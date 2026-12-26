package org.ngplatform.contribution.application;

import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AttestationServiceTest {

    @Test
    void theQuotaCountsCalendarQuartersInUtc() {
        assertEquals(OffsetDateTime.parse("2026-10-01T00:00:00Z"),
                AttestationService.quarterStart(OffsetDateTime.parse("2026-12-26T10:00:00Z")));
        assertEquals(OffsetDateTime.parse("2027-01-01T00:00:00Z"),
                AttestationService.quarterStart(OffsetDateTime.parse("2027-01-01T00:30:00+00:00")));
        // still 31 December in UTC
        assertEquals(OffsetDateTime.parse("2026-10-01T00:00:00Z"),
                AttestationService.quarterStart(OffsetDateTime.parse("2027-01-01T00:30:00+02:00")));
    }
}
