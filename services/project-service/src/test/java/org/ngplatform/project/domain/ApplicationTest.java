package org.ngplatform.project.domain;

import org.junit.jupiter.api.Test;
import org.ngplatform.platform.errors.PlatformException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ApplicationTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-10T10:00:00Z");

    private static Project open(int capacity) {
        Project p = Project.create(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                new ProjectDraft("Build a thing", "A summary that is long enough", null, null,
                        List.of(UUID.randomUUID()), capacity, "Terms", null, null), NOW);
        p.submit(true, 1, 1);
        p.open(List.of(new RewardOffer(UUID.randomUUID(), p.id(), null, RewardType.TRAINING, UUID.randomUUID(),
                null, null, 1, OfferStatus.COMMITTED)), NOW);
        return p;
    }

    private static String code(Runnable r) {
        return assertThrows(PlatformException.class, r::run).code();
    }

    @Test
    void applyChecksStateCapacityAndDuplicates() {
        Project p = open(2);
        UUID person = UUID.randomUUID();
        assertEquals(ProjectErrors.PROJECT_FULL,
                code(() -> Application.submit(UUID.randomUUID(), p, person, "m", List.of(), 2, false, false, NOW)));
        assertEquals(ProjectErrors.APPLICATION_EXISTS,
                code(() -> Application.submit(UUID.randomUUID(), p, person, "m", List.of(), 1, false, true, NOW)));
        assertEquals(ProjectErrors.APPLICATION_EXISTS,
                code(() -> Application.submit(UUID.randomUUID(), p, person, "m", List.of(), 1, true, false, NOW)));
        Application a = Application.submit(UUID.randomUUID(), p, person, "m", List.of(), 1, false, false, NOW);
        assertEquals(ApplicationStatus.SUBMITTED, a.status());
    }

    @Test
    void acceptRechecksCapacityAndDecisionsAreFinal() {
        Project p = open(2);
        Application a = Application.submit(UUID.randomUUID(), p, UUID.randomUUID(), "m", List.of(), 1, false, false,
                NOW);
        assertEquals(ProjectErrors.PROJECT_FULL, code(() -> a.accept(p.ownerId(), null, p, 2, NOW)));
        a.accept(p.ownerId(), "Welcome", p, 1, NOW);
        assertEquals(ApplicationStatus.ACCEPTED, a.status());
        assertEquals(ProjectErrors.INVALID_APPLICATION_STATE, code(() -> a.decline(p.ownerId(), null, NOW)));
        assertEquals(ProjectErrors.INVALID_APPLICATION_STATE, code(() -> a.withdraw(NOW)));
    }

    @Test
    void draftProjectsTakeNoApplications() {
        Project p = Project.create(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                new ProjectDraft("Build a thing", "A summary that is long enough", null, null, List.of(), 2, null,
                        null, null), NOW);
        assertEquals(ProjectErrors.INVALID_PROJECT_STATE,
                code(() -> Application.submit(UUID.randomUUID(), p, UUID.randomUUID(), "m", List.of(), 1, false,
                        false, NOW)));
    }

    @Test
    void erasureWithdrawsOpenApplicationsAndRemovesText() {
        Project p = open(3);
        Application open = Application.submit(UUID.randomUUID(), p, UUID.randomUUID(), "I am Ada", List.of(), 1, false,
                false, NOW);
        open.erase(NOW);
        assertEquals(ApplicationStatus.WITHDRAWN, open.status());
        assertEquals("", open.motivation());

        Application declined = Application.submit(UUID.randomUUID(), p, UUID.randomUUID(), "I am Ada", List.of(), 1,
                false, false, NOW);
        declined.decline(p.ownerId(), "Ada lacks time", NOW);
        declined.erase(NOW);
        assertEquals(ApplicationStatus.DECLINED, declined.status());
        assertEquals(null, declined.reason());
    }

    @Test
    void ownerCannotBeRemoved() {
        Project p = open(3);
        ProjectMember owner = ProjectMember.owner(UUID.randomUUID(), p, NOW);
        assertEquals(ProjectErrors.INVALID_PROJECT_STATE, code(() -> owner.remove(NOW)));
    }
}
