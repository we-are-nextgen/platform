package org.ngplatform.trustsafety.domain;

import org.junit.jupiter.api.Test;
import org.ngplatform.platform.errors.PlatformException;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdentityCheckTest {

    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-29T10:00:00Z");
    static final Duration AGE = Duration.ofDays(90);
    static final Duration WAIT = Duration.ofDays(1);
    static final IdentityInputs GOOD = new IdentityInputs(NOW.minusYears(1), NOW.minusYears(1), 42L,
            NOW.minusYears(3), false);

    @Test
    void anOldLinkedAccountAndBothDeclarationsPass() {
        assertTrue(IdentityRules.failures(GOOD, AGE, NOW).isEmpty());
    }

    @Test
    void everyMissingConditionIsAReason() {
        assertEquals(List.of(IdentityReason.NO_LINKED_ACCOUNT, IdentityReason.NO_ADULT_DECLARATION,
                        IdentityReason.TERMS_NOT_ACCEPTED),
                IdentityRules.failures(new IdentityInputs(null, null, null, null, false), AGE, NOW));
        assertEquals(List.of(IdentityReason.ACCOUNT_SUSPENDED, IdentityReason.ACCOUNT_TOO_NEW),
                IdentityRules.failures(new IdentityInputs(NOW, NOW, 42L, NOW.minusDays(89), true), AGE, NOW));
        assertEquals(List.of(IdentityReason.ACCOUNT_TOO_NEW),
                IdentityRules.failures(new IdentityInputs(NOW, NOW, 42L, null, false), AGE, NOW),
                "an unknown account age does not pass");
    }

    @Test
    void aFailedCheckRunsAgainAfterTheWaitingPeriod() {
        var bad = new IdentityInputs(NOW, NOW, null, null, false);
        IdentityCheck c = IdentityCheck.run(UUID.randomUUID(), UUID.randomUUID(), bad,
                IdentityRules.failures(bad, AGE, NOW), NOW);
        assertEquals(IdentityStatus.FAILED, c.status());
        assertEquals(NOW.plus(WAIT), c.retryAfter(WAIT));
        assertEquals(TrustSafetyErrors.IDENTITY_CHECK_COOLDOWN, assertThrows(PlatformException.class,
                () -> c.rerun(GOOD, List.of(), WAIT, NOW.plusHours(1))).code());
        c.rerun(GOOD, List.of(), WAIT, NOW.plus(WAIT));
        assertEquals(IdentityStatus.PASSED, c.status());
        assertEquals(TrustSafetyErrors.IDENTITY_CHECK_EXISTS,
                assertThrows(PlatformException.class, () -> c.requireRetryable(WAIT, NOW.plusDays(9))).code());
    }

    @Test
    void onlyAFailedCheckGoesToReview() {
        IdentityCheck passed = IdentityCheck.run(UUID.randomUUID(), UUID.randomUUID(), GOOD, List.of(), NOW);
        assertEquals(TrustSafetyErrors.INVALID_IDENTITY_CHECK_STATE,
                assertThrows(PlatformException.class, () -> passed.requestReview(UUID.randomUUID())).code());
        var bad = new IdentityInputs(NOW, NOW, 42L, NOW, false);
        IdentityCheck failed = IdentityCheck.run(UUID.randomUUID(), UUID.randomUUID(), bad,
                List.of(IdentityReason.ACCOUNT_TOO_NEW), NOW);
        failed.requestReview(UUID.randomUUID());
        assertEquals(IdentityStatus.IN_REVIEW, failed.status());
        failed.decide(true, NOW);
        assertEquals(IdentityStatus.PASSED, failed.status());
        assertTrue(failed.reasons().isEmpty());
    }
}
