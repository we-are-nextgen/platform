package org.ngplatform.contribution.domain;

import org.junit.jupiter.api.Test;
import org.ngplatform.platform.errors.PlatformException;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ContributionTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-26T10:00:00Z");

    private static Contribution submitted() {
        return Contribution.submit(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null,
                ContributionType.CODE, null, NOW);
    }

    private static Contribution in(ContributionStatus status) {
        Contribution c = submitted();
        return new Contribution(c.id(), c.contributorId(), c.projectId(), null, c.type(), 1, 0, status,
                Visibility.PROJECT, NOW, null, false, 0);
    }

    private static PlatformException error(Runnable r) {
        return assertThrows(PlatformException.class, r::run);
    }

    @Test
    void startsSubmittedAtLevelZeroVisibleToTheProject() {
        Contribution c = submitted();
        assertEquals(ContributionStatus.SUBMITTED, c.status());
        assertEquals(0, c.level());
        assertEquals(1, c.currentVersion());
        assertEquals(Visibility.PROJECT, c.visibility());
    }

    @Test
    void newVersionsOnlyWhileEditableAndSubmittedAgain() {
        Contribution c = in(ContributionStatus.CHANGES_REQUESTED);
        assertEquals(2, c.addVersion());
        assertEquals(ContributionStatus.SUBMITTED, c.status());
        assertEquals(2, c.evidenceVersion());
        for (ContributionStatus s : List.of(ContributionStatus.VERIFIED, ContributionStatus.REJECTED,
                ContributionStatus.DISPUTED, ContributionStatus.WITHDRAWN)) {
            assertEquals(ContributionErrors.INVALID_CONTRIBUTION_STATE, error(() -> in(s).addVersion()).code());
            assertEquals(ContributionErrors.INVALID_CONTRIBUTION_STATE, error(() -> in(s).evidenceVersion()).code());
        }
    }

    @Test
    void withdrawFromAnyStateButRejected() {
        for (ContributionStatus s : List.of(ContributionStatus.SUBMITTED, ContributionStatus.CHANGES_REQUESTED,
                ContributionStatus.VERIFIED, ContributionStatus.DISPUTED)) {
            Contribution c = in(s);
            c.withdraw();
            assertEquals(ContributionStatus.WITHDRAWN, c.status());
        }
        PlatformException e = error(() -> in(ContributionStatus.REJECTED).withdraw());
        assertEquals(409, e.status());
        assertEquals(ContributionErrors.INVALID_CONTRIBUTION_STATE,
                error(() -> in(ContributionStatus.WITHDRAWN).withdraw()).code());
        assertEquals(ContributionErrors.INVALID_CONTRIBUTION_STATE,
                error(() -> in(ContributionStatus.WITHDRAWN).changeVisibility(Visibility.PUBLIC)).code());
    }

    @Test
    void oneToMaxSkillsWithDatesInOrder() {
        List<UUID> six = java.util.stream.Stream.generate(UUID::randomUUID).limit(6).toList();
        PlatformException tooMany = error(() -> draft(six).check(5));
        assertEquals(ContributionErrors.TOO_MANY_SKILLS, tooMany.code());
        assertEquals(422, tooMany.status());
        draft(six.subList(0, 5)).check(5);
        assertEquals(400, error(() -> draft(Collections.emptyList()).check(5)).status());
        UUID skill = UUID.randomUUID();
        assertEquals(1, draft(List.of(skill, skill)).skillIds().size(), "duplicates count once");
        VersionDraft backwards = new VersionDraft("Title", "Scope of the work", null, LocalDate.of(2026, 12, 2),
                LocalDate.of(2026, 12, 1), List.of(skill));
        assertEquals(400, error(() -> backwards.check(5)).status());
    }

    @Test
    void evidenceNeedsWhatItsKindIsCheckedBy() {
        UUID repo = UUID.randomUUID();
        assertEquals(List.of(), new EvidenceDraft(EvidenceKind.PULL_REQUEST, "42", null, repo).problems("/e"));
        assertEquals(2, new EvidenceDraft(EvidenceKind.PULL_REQUEST, null, "https://x", null).problems("/e").size());
        assertEquals(1, new EvidenceDraft(EvidenceKind.LINK, "ref", null, null).problems("/e").size());
        assertEquals(List.of(), new EvidenceDraft(EvidenceKind.ISSUE, null, "https://x/1", null).problems("/e"));
        assertEquals("/evidence/1/url", error(() -> EvidenceDraft.check(List.of(
                new EvidenceDraft(EvidenceKind.FILE, null, "https://x/f", null),
                new EvidenceDraft(EvidenceKind.FILE, null, null, null)), "/evidence")).fieldErrors().get(0).field());
    }

    private static VersionDraft draft(List<UUID> skills) {
        return new VersionDraft("Title", "Scope of the work", null, null, null, skills);
    }

    @Test
    void levelOneWhenEveryRepositoryItemIsMachineVerified() {
        Contribution c = submitted();
        UUID repo = UUID.randomUUID();
        Evidence pr = Evidence.added(UUID.randomUUID(), c.id(), 1,
                new EvidenceDraft(EvidenceKind.PULL_REQUEST, "1", null, repo));
        Evidence review = Evidence.added(UUID.randomUUID(), c.id(), 1,
                new EvidenceDraft(EvidenceKind.REVIEW, "1#r", null, repo));
        Evidence link = Evidence.added(UUID.randomUUID(), c.id(), 1,
                new EvidenceDraft(EvidenceKind.LINK, null, "https://example.org", null));
        RepositoryFact mine = new RepositoryFact(7L, "me", "MERGED", "https://x", NOW);
        assertEquals(false, c.checkMachineVerified(List.of(link)), "links alone never make level 1");
        assertEquals(false, c.checkMachineVerified(List.of(pr.fetched(mine, true), review, link)));
        assertEquals(true, c.checkMachineVerified(List.of(pr.fetched(mine, true), review.fetched(mine, true), link)));
        assertEquals(1, c.level());
        assertEquals(false, c.checkMachineVerified(List.of(pr.fetched(mine, true))), "only once");
        Contribution verified = in(ContributionStatus.VERIFIED);
        assertEquals(false, verified.checkMachineVerified(List.of(pr.fetched(mine, true))));
    }

    @Test
    void matchingIsOnTheNumericAccountId() {
        RepositoryFact fact = new RepositoryFact(7L, "renamed-login", "OPEN", null, NOW);
        assertEquals(true, fact.matches(java.util.Set.of(7L, 8L)));
        assertEquals(false, fact.matches(java.util.Set.of(8L)));
        assertEquals(false, new RepositoryFact(null, "x", "OPEN", null, NOW).matches(java.util.Set.of(7L)));
    }

    @Test
    void noWithdrawalOnceTheRewardIsDelivered() {
        Contribution c = in(ContributionStatus.VERIFIED);
        c.rewardDelivered();
        PlatformException e = error(c::withdraw);
        assertEquals(ContributionErrors.REWARD_ALREADY_DELIVERED, e.code());
        assertEquals(409, e.status());
    }

    @Test
    void verifiersDecideOnlyOnSubmittedRecords() {
        Contribution attested = in(ContributionStatus.SUBMITTED);
        attested.attest(3, NOW);
        assertEquals(ContributionStatus.VERIFIED, attested.status());
        assertEquals(3, attested.level());
        assertEquals(NOW, attested.verifiedAt());

        Contribution rejected = in(ContributionStatus.SUBMITTED);
        rejected.reject();
        assertEquals(ContributionStatus.REJECTED, rejected.status());

        Contribution changes = in(ContributionStatus.SUBMITTED);
        changes.requestChanges();
        assertEquals(ContributionStatus.CHANGES_REQUESTED, changes.status());
        assertEquals(2, changes.addVersion());
        assertEquals(ContributionStatus.SUBMITTED, changes.status());

        for (ContributionStatus s : List.of(ContributionStatus.CHANGES_REQUESTED, ContributionStatus.VERIFIED,
                ContributionStatus.REJECTED, ContributionStatus.DISPUTED, ContributionStatus.WITHDRAWN)) {
            assertEquals(ContributionErrors.INVALID_CONTRIBUTION_STATE, error(() -> in(s).attest(2, NOW)).code());
            assertEquals(ContributionErrors.INVALID_CONTRIBUTION_STATE, error(() -> in(s).reject()).code());
        }
    }

    @Test
    void onlyVerifiedRecordsAreDisputed() {
        Contribution c = in(ContributionStatus.VERIFIED);
        c.dispute();
        assertEquals(ContributionStatus.DISPUTED, c.status());
        assertEquals(ContributionErrors.INVALID_CONTRIBUTION_STATE,
                error(() -> in(ContributionStatus.SUBMITTED).dispute()).code());
    }

    @Test
    void aDismissedDisputeRestoresTheRecordAnUpheldOneRejectsIt() {
        Contribution dismissed = disputedAtLevel(2);
        assertEquals(true, dismissed.disputeResolved(false, List.of()));
        assertEquals(ContributionStatus.VERIFIED, dismissed.status());
        assertEquals(2, dismissed.level());

        Evidence verified = new Evidence(UUID.randomUUID(), dismissed.id(), 1, EvidenceKind.PULL_REQUEST, "1", null,
                UUID.randomUUID(), "dev", true, NOW, null);
        Contribution upheld = disputedAtLevel(2);
        upheld.disputeResolved(true, List.of(verified));
        assertEquals(ContributionStatus.REJECTED, upheld.status());
        assertEquals(1, upheld.level(), "the machine check still holds");

        Contribution noEvidence = disputedAtLevel(3);
        noEvidence.disputeResolved(true, List.of());
        assertEquals(0, noEvidence.level());

        Contribution withdrawn = in(ContributionStatus.WITHDRAWN);
        assertEquals(false, withdrawn.disputeResolved(true, List.of()));
        assertEquals(ContributionStatus.WITHDRAWN, withdrawn.status());
    }

    private static Contribution disputedAtLevel(int level) {
        Contribution c = submitted();
        return new Contribution(c.id(), c.contributorId(), c.projectId(), null, c.type(), 1, level,
                ContributionStatus.DISPUTED, Visibility.PROJECT, NOW, NOW, false, 0);
    }
}
