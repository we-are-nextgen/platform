package org.ngplatform.repo.domain;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LinkedRepositoryTest {

    static final RepositoryInfo INFO = new RepositoryInfo(7L, "acme/one", "main", false);

    static LinkedRepository linked() {
        return LinkedRepository.link(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), INFO, false);
    }

    @Test
    void unlinkingIsAnnouncedOnce() {
        LinkedRepository r = linked();
        assertTrue(r.unlink());
        assertEquals(LinkStatus.UNLINKED, r.status());
        assertFalse(r.accessLost(), "an unlinked repository cannot lose access");
    }

    @Test
    void lostAccessIsAnnouncedOnceAndUnlinkingLaterIsQuiet() {
        LinkedRepository r = linked();
        assertTrue(r.accessLost());
        assertFalse(r.accessLost());
        assertEquals(LinkStatus.ACCESS_LOST, r.status());
        assertFalse(r.unlink(), "RepositoryUnlinked was published when access was lost");
        assertEquals(LinkStatus.UNLINKED, r.status());
    }

    @Test
    void relinkingTakesTheNewProjectAndGitHubsDetails() {
        LinkedRepository r = linked();
        r.unlink();
        UUID project = UUID.randomUUID();
        r.relink(project, new RepositoryInfo(7L, "acme/renamed", "trunk", true), true);
        assertEquals(LinkStatus.LINKED, r.status());
        assertEquals(project, r.projectId());
        assertEquals("acme/renamed", r.fullName());
        assertEquals("trunk", r.defaultBranch());
        assertTrue(r.privateRepository());
        assertTrue(r.publicEvidence());
    }

    @Test
    void aLinkedRepositoryCannotBeRelinked() {
        LinkedRepository r = linked();
        assertThrows(IllegalStateException.class, () -> r.relink(UUID.randomUUID(), INFO, false));
    }
}
