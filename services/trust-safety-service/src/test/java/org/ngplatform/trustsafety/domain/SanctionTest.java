package org.ngplatform.trustsafety.domain;

import org.junit.jupiter.api.Test;
import org.ngplatform.platform.errors.PlatformException;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SanctionTest {

    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-29T10:00:00Z");

    Sanction sanction(OffsetDateTime until) {
        return Sanction.apply(UUID.randomUUID(), UUID.randomUUID(), SanctionSubject.PERSON, UUID.randomUUID(),
                SanctionType.LEVEL_CAP, "Reciprocal attestations", until, UUID.randomUUID(), NOW);
    }

    @Test
    void liftingEndsItOnce() {
        Sanction s = sanction(null);
        s.lift("Appeal upheld", NOW);
        assertEquals(SanctionStatus.LIFTED, s.status());
        assertEquals("Appeal upheld", s.liftReason());
        assertEquals(TrustSafetyErrors.INVALID_SANCTION_STATE,
                assertThrows(PlatformException.class, () -> s.lift("Again", NOW)).code());
    }

    @Test
    void expiresOnlyAfterItsUntilDate() {
        Sanction s = sanction(NOW.plusDays(7));
        assertThrows(PlatformException.class, () -> s.expire(NOW));
        s.expire(NOW.plusDays(7));
        assertEquals(SanctionStatus.EXPIRED, s.status());
        assertThrows(PlatformException.class, () -> sanction(null).expire(NOW));
    }
}
