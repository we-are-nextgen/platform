package org.ngplatform.repo.domain;

import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountSignalsTest {

    @Test
    void anAccountGitHubNoLongerShowsKeepsItsLastDataAndIsSuspended() {
        OffsetDateTime created = OffsetDateTime.parse("2015-03-01T10:00:00Z");
        OffsetDateTime then = OffsetDateTime.parse("2026-01-01T00:00:00Z");
        OffsetDateTime now = OffsetDateTime.parse("2026-12-29T00:00:00Z");
        AccountSignals seen = new AccountSignals(7, "octo", created, false, 12, then);
        AccountSignals gone = seen.gone(now);
        assertFalse(seen.suspended());
        assertTrue(gone.suspended());
        assertEquals("octo", gone.login());
        assertEquals(created, gone.accountCreatedAt());
        assertEquals(12, gone.publicRepos());
        assertEquals(now, gone.fetchedAt());
    }

    @Test
    void aLoginAndAFetchTimeAreRequired() {
        assertThrows(NullPointerException.class, () -> new AccountSignals(7, null, null, false, 0,
                OffsetDateTime.now()));
        assertThrows(NullPointerException.class, () -> new AccountSignals(7, "octo", null, false, 0, null));
    }
}
