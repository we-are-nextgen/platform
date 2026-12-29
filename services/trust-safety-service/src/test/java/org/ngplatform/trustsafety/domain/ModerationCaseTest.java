package org.ngplatform.trustsafety.domain;

import org.junit.jupiter.api.Test;
import org.ngplatform.platform.errors.PlatformException;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModerationCaseTest {

    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-29T10:00:00Z");

    ModerationCase vetting() {
        return ModerationCase.open(UUID.randomUUID(), CaseKind.VETTING, CasePriority.NORMAL, "ORGANISATION",
                UUID.randomUUID(), Map.of("name", "Acme"), NOW);
    }

    @Test
    void assigningPutsTheCaseInReview() {
        ModerationCase c = vetting();
        UUID moderator = UUID.randomUUID();
        c.assign(moderator);
        assertEquals(CaseStatus.IN_REVIEW, c.status());
        assertEquals(moderator, c.assigneeId());
        assertEquals(1, c.version());
    }

    @Test
    void resolvingNeedsAnOutcomeOfTheKind() {
        ModerationCase c = vetting();
        PlatformException e = assertThrows(PlatformException.class,
                () -> c.resolve(CaseOutcome.UPHELD, "Wrong kind", UUID.randomUUID(), NOW));
        assertEquals(TrustSafetyErrors.INVALID_CASE_OUTCOME, e.code());
        c.resolve(CaseOutcome.VETTED, "Company register checked", UUID.randomUUID(), NOW);
        assertEquals(CaseStatus.RESOLVED, c.status());
        assertEquals(CaseOutcome.VETTED, c.outcome());
    }

    @Test
    void aResolvedCaseCannotChange() {
        ModerationCase c = vetting();
        c.resolve(CaseOutcome.REJECTED, "No company found", UUID.randomUUID(), NOW);
        assertEquals(TrustSafetyErrors.INVALID_CASE_STATE,
                assertThrows(PlatformException.class, () -> c.assign(UUID.randomUUID())).code());
        assertEquals(TrustSafetyErrors.INVALID_CASE_STATE, assertThrows(PlatformException.class,
                () -> c.resolve(CaseOutcome.VETTED, "Again", UUID.randomUUID(), NOW)).code());
    }

    @Test
    void eachKindHasItsOutcomes() {
        assertTrue(CaseKind.REWARD_PROBLEM.allows(CaseOutcome.REPLACE_CODE));
        assertTrue(CaseKind.IDENTITY.allows(CaseOutcome.PASSED));
        assertTrue(CaseKind.APPEAL.allows(CaseOutcome.UPHELD));
        assertFalse(CaseKind.REPORT.allows(CaseOutcome.VETTED));
        assertFalse(CaseKind.INTEGRITY.allows(CaseOutcome.DISMISSED));
    }
}
