package org.ngplatform.contribution.application.port;

import java.util.UUID;

/** contribution.person-summary (LLD 23.3: Redis, 10 minutes), cleared when the person's verified records change. */
public interface SummaryCache {

    /** Clears the person's summary once the current transaction commits (at once outside a transaction). */
    void evictAfterCommit(UUID personId);
}
