package org.ngplatform.contribution.domain;

import org.junit.jupiter.api.Test;
import org.ngplatform.contribution.domain.AttestationRules.VerifierFacts;
import org.ngplatform.platform.errors.PlatformException;
import org.ngplatform.platform.errors.SharedErrorCodes;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The verifier-eligibility, level-cap, quality and request rules of LLD 23.3. */
class AttestationRulesTest {

    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-26T10:00:00Z");
    static final UUID VERIFIER = UUID.randomUUID();
    static final UUID CONTRIBUTOR = UUID.randomUUID();
    static final UUID PROJECT = UUID.randomUUID();
    static final UUID SKILL = UUID.randomUUID();
    static final UUID FUNDER = UUID.randomUUID();
    static final String SCOPE = "Implemented the keyboard navigation of the checkout form and its tests";

    /** A maintainer holding Demonstrated in the claimed skill, nothing else in the way. */
    static Facts facts() {
        return new Facts();
    }

    static final class Facts {
        UUID verifier = VERIFIER;
        ProjectMembership membership = new ProjectMembership(PROJECT, VERIFIER, ProjectRole.MAINTAINER, true);
        Map<UUID, String> levels = Map.of(SKILL, "DEMONSTRATED");
        boolean vetted = true;
        boolean exception = true;
        Set<UUID> shared = Set.of();
        boolean sanctioned = false;
        int attested = 0;
        Set<UUID> funders = Set.of();
        Set<UUID> verifierFunders = Set.of();

        Facts owner() {
            membership = new ProjectMembership(PROJECT, VERIFIER, ProjectRole.OWNER, true);
            return this;
        }

        VerifierFacts build() {
            return new VerifierFacts(verifier, CONTRIBUTOR, membership, levels, vetted, exception, shared, sanctioned,
                    attested, 30, 3600, funders, verifierFunders);
        }
    }

    static PlatformException error(Runnable r) {
        return assertThrows(PlatformException.class, r::run);
    }

    static String code(Facts f, AttestationDecision d) {
        return error(() -> AttestationRules.eligibility(f.build(), d)).code();
    }

    static ContributionVersion version(String scope, String outcome) {
        return new ContributionVersion(UUID.randomUUID(), 1, "Title", scope, outcome, null, null, List.of(SKILL),
                CONTRIBUTOR, NOW);
    }

    static Evidence evidence(EvidenceKind kind) {
        return new Evidence(UUID.randomUUID(), UUID.randomUUID(), 1, kind, "1", null, null, null, false, null, null);
    }

    @Test
    void aVerifierWithDemonstratedInAClaimedSkillAttestsOnSkillLevel() {
        assertEquals(VerifierBasis.SKILL_LEVEL, AttestationRules.eligibility(facts().build(),
                AttestationDecision.ATTEST));
        Facts higher = facts();
        higher.levels = Map.of(SKILL, "RECOGNISED");
        assertEquals(VerifierBasis.SKILL_LEVEL, AttestationRules.eligibility(higher.build(),
                AttestationDecision.ATTEST));
    }

    @Test
    void theContributorCannotDecideOnTheirOwnContribution() {
        Facts f = facts();
        f.verifier = CONTRIBUTOR;
        assertEquals(ContributionErrors.SELF_ATTESTATION, code(f, AttestationDecision.ATTEST));
        assertEquals(ContributionErrors.SELF_ATTESTATION, code(f, AttestationDecision.REJECT));
    }

    @Test
    void onlyActiveOwnersAndMaintainersDecide() {
        Facts none = facts();
        none.membership = null;
        assertEquals(SharedErrorCodes.FORBIDDEN, code(none, AttestationDecision.ATTEST));
        Facts member = facts();
        member.membership = new ProjectMembership(PROJECT, VERIFIER, ProjectRole.MEMBER, true);
        assertEquals(SharedErrorCodes.FORBIDDEN, code(member, AttestationDecision.REQUEST_CHANGES));
        Facts former = facts();
        former.membership = new ProjectMembership(PROJECT, VERIFIER, ProjectRole.MAINTAINER, false);
        assertEquals(SharedErrorCodes.FORBIDDEN, code(former, AttestationDecision.ATTEST));
    }

    @Test
    void sanctionsAndSharedOrganisationsMakeAVerifierIneligible() {
        Facts sanctioned = facts();
        sanctioned.sanctioned = true;
        assertEquals(ContributionErrors.VERIFIER_NOT_ELIGIBLE, code(sanctioned, AttestationDecision.ATTEST));
        Facts shared = facts();
        shared.shared = Set.of(UUID.randomUUID());
        assertEquals(ContributionErrors.VERIFIER_NOT_ELIGIBLE, code(shared, AttestationDecision.REJECT));
    }

    @Test
    void withoutASkillLevelOnlyTheOwnerOfAVettedProjectWithTheLaunchException() {
        Facts declared = facts();
        declared.levels = Map.of(SKILL, "DECLARED");
        assertEquals(ContributionErrors.VERIFIER_NOT_ELIGIBLE, code(declared, AttestationDecision.ATTEST));

        Facts owner = facts().owner();
        owner.levels = Map.of();
        assertEquals(VerifierBasis.VETTED_PROJECT_OWNER, AttestationRules.eligibility(owner.build(),
                AttestationDecision.ATTEST));

        Facts maintainer = facts();
        maintainer.levels = Map.of();
        assertEquals(ContributionErrors.VERIFIER_NOT_ELIGIBLE, code(maintainer, AttestationDecision.ATTEST));

        Facts switchedOff = facts().owner();
        switchedOff.levels = Map.of();
        switchedOff.exception = false;
        assertEquals(ContributionErrors.VERIFIER_NOT_ELIGIBLE, code(switchedOff, AttestationDecision.ATTEST));

        Facts notVetted = facts().owner();
        notVetted.levels = Map.of();
        notVetted.vetted = false;
        assertEquals(ContributionErrors.VERIFIER_NOT_ELIGIBLE, code(notVetted, AttestationDecision.ATTEST));
    }

    @Test
    void theQuarterlyQuotaLimitsAttestationsOnly() {
        Facts f = facts();
        f.attested = 30;
        PlatformException e = error(() -> AttestationRules.eligibility(f.build(), AttestationDecision.ATTEST));
        assertEquals(ContributionErrors.VERIFIER_QUOTA_REACHED, e.code());
        assertEquals(3600, e.retryAfterSeconds());
        assertEquals(VerifierBasis.SKILL_LEVEL, AttestationRules.eligibility(f.build(), AttestationDecision.REJECT));

        Facts last = facts();
        last.attested = 29;
        assertTrue(AttestationRules.reachesQuota(last.build()));
        last.attested = 28;
        assertFalse(AttestationRules.reachesQuota(last.build()));
    }

    @Test
    void sponsorIndependenceIsCheckedPerProject() {
        Facts sole = facts();
        sole.funders = Set.of(FUNDER);
        sole.verifierFunders = Set.of(FUNDER);
        assertEquals(ContributionErrors.VERIFIER_NOT_ELIGIBLE, code(sole, AttestationDecision.ATTEST));
        assertEquals(VerifierBasis.SKILL_LEVEL, AttestationRules.eligibility(sole.build(),
                AttestationDecision.REQUEST_CHANGES));

        Facts two = facts();
        two.funders = Set.of(FUNDER, UUID.randomUUID());
        two.verifierFunders = Set.of(FUNDER);
        assertEquals(VerifierBasis.SKILL_LEVEL, AttestationRules.eligibility(two.build(), AttestationDecision.ATTEST));

        Facts independent = facts();
        independent.funders = Set.of(FUNDER);
        assertEquals(VerifierBasis.SKILL_LEVEL, AttestationRules.eligibility(independent.build(),
                AttestationDecision.ATTEST));
    }

    @Test
    void levelCapForSingleMemberUnvettedOrSanctionedProjects() {
        assertNull(AttestationRules.levelCap(2, true, false));
        assertEquals("The project has a single member", AttestationRules.levelCap(1, true, false));
        assertEquals("The project's organisation is not vetted", AttestationRules.levelCap(3, false, false));
        assertEquals("A level cap applies", AttestationRules.levelCap(3, true, true));
    }

    @Test
    void levelTwoNeedsEvidenceAndScope() {
        AttestationRules.quality(2, version(SCOPE, null), List.of(evidence(EvidenceKind.PULL_REQUEST)), 50);
        assertEquals(ContributionErrors.EVIDENCE_REQUIRED, error(() ->
                AttestationRules.quality(2, version(SCOPE, null), List.of(), 50)).code());
        assertEquals(ContributionErrors.EVIDENCE_REQUIRED, error(() -> AttestationRules.quality(2,
                version("  Too short  ", null), List.of(evidence(EvidenceKind.PULL_REQUEST)), 50)).code());
    }

    @Test
    void levelThreeNeedsAnOutcomeAndOutcomeEvidence() {
        List<Evidence> pr = List.of(evidence(EvidenceKind.PULL_REQUEST));
        assertEquals(ContributionErrors.OUTCOME_EVIDENCE_REQUIRED, error(() ->
                AttestationRules.quality(3, version(SCOPE, null), pr, 50)).code());
        assertEquals(ContributionErrors.OUTCOME_EVIDENCE_REQUIRED, error(() ->
                AttestationRules.quality(3, version(SCOPE, "Checkout errors fell by half"), pr, 50)).code());
        AttestationRules.quality(3, version(SCOPE, "Checkout errors fell by half"),
                List.of(evidence(EvidenceKind.PULL_REQUEST), evidence(EvidenceKind.LINK)), 50);
    }

    @Test
    void attestConfirmsClaimedSkillsOnly() {
        ContributionVersion v = version(SCOPE, null);
        assertEquals(List.of(SKILL), AttestationRules.confirmedSkills(AttestationDecision.ATTEST, null, null, null, v));
        assertEquals(List.of(SKILL), AttestationRules.confirmedSkills(AttestationDecision.ATTEST,
                List.of(SKILL, SKILL), 3, null, v));
        assertEquals(List.of(SKILL), AttestationRules.confirmedSkills(AttestationDecision.ATTEST, List.of(), null,
                null, v), "an empty list confirms every claimed skill");
        assertEquals(SharedErrorCodes.VALIDATION_FAILED, error(() -> AttestationRules.confirmedSkills(
                AttestationDecision.ATTEST, List.of(UUID.randomUUID()), null, null, v)).code());
        assertEquals(SharedErrorCodes.VALIDATION_FAILED, error(() -> AttestationRules.confirmedSkills(
                AttestationDecision.ATTEST, null, 1, null, v)).code());
    }

    @Test
    void rejectionsAndChangeRequestsGiveAReasonAndNoLevel() {
        ContributionVersion v = version(SCOPE, null);
        assertEquals(List.of(), AttestationRules.confirmedSkills(AttestationDecision.REJECT, null, null,
                "The pull request is someone else's", v));
        assertEquals(SharedErrorCodes.VALIDATION_FAILED, error(() -> AttestationRules.confirmedSkills(
                AttestationDecision.REQUEST_CHANGES, null, null, " ", v)).code());
        assertEquals(SharedErrorCodes.VALIDATION_FAILED, error(() -> AttestationRules.confirmedSkills(
                AttestationDecision.REJECT, null, 2, "Not enough", v)).code());
    }

    @Test
    void theSnapshotHoldsNoPersonIds() {
        VerifierFacts f = facts().build();
        Map<String, Object> s = AttestationRules.snapshot(f, VerifierBasis.SKILL_LEVEL, 3, 1);
        assertEquals("SKILL_LEVEL", s.get("basis"));
        assertEquals("MAINTAINER", s.get("projectRole"));
        assertFalse(s.toString().contains(VERIFIER.toString()));
        assertFalse(s.toString().contains(CONTRIBUTOR.toString()));
    }
}
