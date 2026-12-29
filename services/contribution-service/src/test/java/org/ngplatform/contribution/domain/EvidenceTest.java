package org.ngplatform.contribution.domain;

import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EvidenceTest {

    static final OffsetDateTime READ = OffsetDateTime.parse("2026-12-01T10:00:00Z");

    @Test
    void anUnreadableItemKeepsItsLastReadAndOnlyRecordsTheReason() {
        Evidence verified = new Evidence(UUID.randomUUID(), UUID.randomUUID(), 1, EvidenceKind.PULL_REQUEST, "1",
                null, UUID.randomUUID(), "dev", true, READ, null);
        Evidence lost = verified.unavailable("ACCESS_LOST");
        assertEquals("ACCESS_LOST", lost.unavailableReason());
        assertTrue(lost.machineVerified());
        assertEquals("dev", lost.matchedAccount());
        assertEquals(READ, lost.fetchedAt());
    }

    @Test
    void aReadClearsTheReason() {
        Evidence unreadable = new Evidence(UUID.randomUUID(), UUID.randomUUID(), 1, EvidenceKind.PULL_REQUEST, "1",
                null, UUID.randomUUID(), null, false, null, "NOT_FOUND");
        Evidence read = unreadable.fetched(new RepositoryFact(7L, "dev", "MERGED", "https://x", READ), true);
        assertNull(read.unavailableReason());
        assertTrue(read.machineVerified());
    }
}
