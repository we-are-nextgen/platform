package org.ngplatform.project.domain;

import org.junit.jupiter.api.Test;
import org.ngplatform.platform.errors.PlatformException;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-10T10:00:00Z");

    private static Project draft() {
        return Project.create(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                new ProjectDraft("Build a thing", "A summary that is long enough", null, null,
                        List.of(UUID.randomUUID()), 3, "Vouchers per milestone", null, null), NOW);
    }

    private static RewardOffer offer(Project p, OfferStatus status) {
        return new RewardOffer(UUID.randomUUID(), p.id(), null, RewardType.VOUCHER, UUID.randomUUID(), null, null, 1,
                status);
    }

    private static String code(Runnable r) {
        return assertThrows(PlatformException.class, r::run).code();
    }

    @Test
    void submitNeedsVettingAndACompleteProject() {
        Project p = draft();
        assertEquals(ProjectErrors.ORGANISATION_NOT_VETTED, code(() -> p.submit(false, 1, 1)));
        assertEquals(ProjectErrors.PROJECT_INCOMPLETE, code(() -> p.submit(true, 0, 1)));
        assertEquals(ProjectErrors.PROJECT_INCOMPLETE, code(() -> p.submit(true, 1, 0)));
        StateChange change = p.submit(true, 1, 1);
        assertEquals(ProjectStatus.DRAFT, change.from());
        assertEquals(ProjectStatus.IN_REVIEW, p.status());
    }

    @Test
    void opensOnlyWhenEveryLiveOfferIsCommitted() {
        Project p = draft();
        p.submit(true, 1, 1);
        assertEquals(ProjectErrors.PROJECT_NOT_FUNDED,
                code(() -> p.open(List.of(offer(p, OfferStatus.COMMITTED), offer(p, OfferStatus.OFFERED)), NOW)));
        p.open(List.of(offer(p, OfferStatus.COMMITTED), offer(p, OfferStatus.WITHDRAWN)), NOW);
        assertEquals(ProjectStatus.OPEN, p.status());
    }

    @Test
    void returnGoesBackToDraft() {
        Project p = draft();
        p.submit(true, 1, 1);
        StateChange change = p.returnToDraft("Payment terms are unclear");
        assertEquals(ProjectStatus.DRAFT, p.status());
        assertEquals("Payment terms are unclear", change.reason());
    }

    @Test
    void startPauseResumeComplete() {
        Project p = opened();
        assertEquals(ProjectErrors.INVALID_PROJECT_STATE, code(() -> p.start(1, NOW)));
        p.start(2, NOW);
        p.pause("Holiday");
        assertEquals("Holiday", p.pauseReason());
        p.resume(NOW);
        assertEquals(ProjectStatus.IN_PROGRESS, p.status());
        Milestone open = Milestone.plan(UUID.randomUUID(), p.id(), 1, "First", null, null, null);
        assertEquals(ProjectErrors.MILESTONES_OPEN, code(() -> p.complete(List.of(open), NOW)));
        open.signOff(p.ownerId(), NOW);
        p.complete(List.of(open), NOW);
        assertEquals(ProjectStatus.COMPLETED, p.status());
        assertEquals(ProjectErrors.INVALID_PROJECT_STATE, code(() -> p.abandon("too late")));
    }

    @Test
    void suspensionPausesAndBlocksResume() {
        Project p = opened();
        StateChange change = p.suspend("Spam");
        assertEquals(ProjectStatus.PAUSED, change.to());
        assertEquals(ProjectErrors.INVALID_PROJECT_STATE, code(() -> p.resume(NOW)));
        Project done = draft();
        assertNull(done.suspend("x"));
        assertTrue(done.suspended());
    }

    @Test
    void onlyDescriptionCapacityAndEndDateChangeOnceLive() {
        Project p = opened();
        assertEquals(ProjectErrors.INVALID_PROJECT_STATE, code(() -> p.update(
                new ProjectDraft("New title", null, null, null, null, null, null, null, null), 1)));
        assertEquals(ProjectErrors.INVALID_PROJECT_STATE, code(() -> p.update(
                new ProjectDraft(null, null, null, null, null, 1, null, null, null), 2)));
        p.update(new ProjectDraft(null, null, "More detail", null, null, 5, null, null, null), 2);
        assertEquals(5, p.capacity());
        assertEquals("More detail", p.description());
    }

    @Test
    void inactivityWarnsThenAbandons() {
        Project p = opened();
        Duration warn = Duration.ofDays(45);
        Duration abandon = Duration.ofDays(60);
        assertFalse(p.needsInactivityWarning(NOW.plusDays(44), warn));
        assertTrue(p.needsInactivityWarning(NOW.plusDays(45), warn));
        assertFalse(p.isInactive(NOW.plusDays(61), abandon));
        p.markInactivityWarned(NOW.plusDays(45));
        assertFalse(p.needsInactivityWarning(NOW.plusDays(46), warn));
        assertTrue(p.isInactive(NOW.plusDays(60), abandon));
        p.touch(NOW.plusDays(50));
        assertFalse(p.isInactive(NOW.plusDays(60), abandon));
        assertTrue(p.inactivityWarnedAt() == null);
    }

    @Test
    void aLiftedSuspensionLeavesTheProjectPausedForItsOwner() {
        Project p = opened();
        assertFalse(p.liftSuspension());
        p.suspend("Misleading reward");
        assertEquals(ProjectErrors.INVALID_PROJECT_STATE, code(() -> p.resume(NOW)));
        assertTrue(p.liftSuspension());
        assertEquals(ProjectStatus.PAUSED, p.status());
        assertEquals("Suspension lifted", p.pauseReason());
        p.resume(NOW);
        assertEquals(ProjectStatus.OPEN, p.status());
    }

    private static Project opened() {
        Project p = draft();
        p.submit(true, 1, 1);
        p.open(List.of(offer(p, OfferStatus.COMMITTED)), NOW);
        return p;
    }
}
