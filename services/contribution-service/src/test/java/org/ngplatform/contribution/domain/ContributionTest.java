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
                Visibility.PROJECT, NOW, null, 0);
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
}
