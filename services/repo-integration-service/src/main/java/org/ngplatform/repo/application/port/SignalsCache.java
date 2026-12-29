package org.ngplatform.repo.application.port;

import java.util.Collection;

/** repo.account-signals (Redis, 24 hours). */
public interface SignalsCache {

    String NAME = "repo.account-signals";

    /** Drops the accounts' entries once the current transaction commits (at once outside a transaction). */
    void evictAfterCommit(Collection<Long> externalAccountIds);
}
