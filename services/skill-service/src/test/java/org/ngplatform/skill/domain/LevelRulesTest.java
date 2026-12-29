package org.ngplatform.skill.domain;

import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** LLD 23.4 level calculation with the D40 defaults. */
class LevelRulesTest {

    static final LevelRules RULES = new LevelRules(1, 3, 2, 1, Period.ofMonths(12), 2, Period.ofMonths(24));
    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-29T10:00:00Z");
    static final UUID PERSON = UUID.randomUUID();
    static final UUID SKILL = UUID.randomUUID();
    static final UUID V1 = UUID.randomUUID();
    static final UUID V2 = UUID.randomUUID();

    @Test
    void noEvidenceAndNotDeclaredIsNoLevel() {
        assertTrue(RULES.compute(PERSON, SKILL, false, List.of(), NOW).isEmpty());
    }

    @Test
    void declaredWithoutEvidenceIsDeclared() {
        var s = RULES.compute(PERSON, SKILL, true, List.of(), NOW).orElseThrow();
        assertEquals(SkillLevel.DECLARED, s.level());
        assertEquals(0, s.verifiedCount());
        assertFalse(s.dated());
    }

    @Test
    void oneAttestedContributionIsDemonstrated() {
        var s = compute(e(V1, 2, "CODE", 1));
        assertEquals(SkillLevel.DEMONSTRATED, s.level());
        assertEquals(1, s.verifiedCount());
        assertEquals(1, s.distinctVerifiers());
    }

    @Test
    void threeFromOneVerifierStayDemonstrated() {
        assertEquals(SkillLevel.DEMONSTRATED, compute(e(V1, 2, "CODE", 1), e(V1, 2, "CODE", 2),
                e(V1, 2, "CODE", 3)).level());
    }

    @Test
    void threeFromTwoVerifiersAreEstablished() {
        var s = compute(e(V1, 2, "CODE", 1), e(V1, 2, "CODE", 2), e(V2, 2, "CODE", 3));
        assertEquals(SkillLevel.ESTABLISHED, s.level());
        assertEquals(2, s.distinctVerifiers());
    }

    @Test
    void oneAtLevelThreeIsEstablished() {
        var s = compute(e(V1, 3, "CODE", 1));
        assertEquals(SkillLevel.ESTABLISHED, s.level());
        assertEquals(1, s.level3Count());
    }

    @Test
    void recognisedNeedsTwelveMonthsAndTwoReviewsOrMentoring() {
        var spread = new ArrayList<>(List.of(e(V1, 3, "CODE", 400), e(V2, 2, "REVIEW", 30),
                e(V2, 2, "TEACHING_MENTORING", 10)));
        assertEquals(SkillLevel.RECOGNISED, compute(spread.toArray(LevelEvidence[]::new)).level());

        // not spread over 12 months
        assertEquals(SkillLevel.ESTABLISHED, compute(e(V1, 3, "CODE", 100), e(V2, 2, "REVIEW", 30),
                e(V2, 2, "TEACHING_MENTORING", 10)).level());
        // one mentoring contribution only
        assertEquals(SkillLevel.ESTABLISHED, compute(e(V1, 3, "CODE", 400), e(V2, 2, "REVIEW", 30),
                e(V2, 2, "CODE", 10)).level());
    }

    @Test
    void evidenceHeldBackByReciprocityDoesNotCount() {
        var held = new LevelEvidence(UUID.randomUUID(), V1, 3, "CODE", false, NOW.minusDays(1));
        assertTrue(RULES.compute(PERSON, SKILL, false, List.of(held), NOW).isEmpty());
        assertEquals(SkillLevel.DECLARED, RULES.compute(PERSON, SKILL, true, List.of(held), NOW).orElseThrow().level());
    }

    @Test
    void noNewEvidenceForTwentyFourMonthsIsDatedAndKeepsTheLevel() {
        var s = compute(e(V1, 3, "CODE", 24 * 31));
        assertEquals(SkillLevel.ESTABLISHED, s.level());
        assertTrue(s.dated());
        assertFalse(compute(e(V1, 3, "CODE", 24 * 31), e(V1, 2, "CODE", 5)).dated());
    }

    private static PersonSkill compute(LevelEvidence... evidence) {
        return RULES.compute(PERSON, SKILL, false, List.of(evidence), NOW).orElseThrow();
    }

    private static LevelEvidence e(UUID verifier, int level, String type, int daysAgo) {
        return new LevelEvidence(UUID.randomUUID(), verifier, level, type, true, NOW.minusDays(daysAgo));
    }
}
