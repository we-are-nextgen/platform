package org.ngplatform.repo.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EvidenceFactTest {

    static EvidenceFact pr(EvidenceState state, Long author) {
        return EvidenceFact.read(EvidenceKind.PULL_REQUEST, "42",
                new RepositoryItem(state, author, "dev", "https://github.com/a/b/pull/42", "abc"));
    }

    @Test
    void theHashFollowsWhatTheFactSays() {
        assertEquals(pr(EvidenceState.OPEN, 7L).contentHash(), pr(EvidenceState.OPEN, 7L).contentHash());
        assertNotEquals(pr(EvidenceState.OPEN, 7L).contentHash(), pr(EvidenceState.MERGED, 7L).contentHash());
        assertNotEquals(pr(EvidenceState.OPEN, 7L).contentHash(), pr(EvidenceState.OPEN, 8L).contentHash());
    }

    @Test
    void withoutAnAuthorThereIsNoLogin() {
        assertNull(pr(EvidenceState.OPEN, null).authorLogin());
    }

    @Test
    void unavailableFactsCarryAReasonAndNoAuthor() {
        EvidenceFact f = EvidenceFact.unavailable(EvidenceKind.ISSUE, "x", UnavailableReason.INVALID_REFERENCE,
                "https://github.com/a/b");
        assertFalse(f.available());
        assertNull(f.authorAccountId());
        assertThrows(IllegalArgumentException.class, () -> new EvidenceFact(EvidenceKind.ISSUE, "1",
                EvidenceState.OPEN, null, null, UnavailableReason.NOT_FOUND, "u", null));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceFact(EvidenceKind.ISSUE, "1",
                EvidenceState.UNAVAILABLE, null, null, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> new RepositoryItem(EvidenceState.UNAVAILABLE, null, null,
                "u", null));
    }
}
