package org.ngplatform.repo.infrastructure.cache;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.TransactionSynchronizationRegistry;
import org.ngplatform.platform.cache.CacheInvalidator;
import org.ngplatform.repo.application.port.SignalsCache;

import java.util.Collection;
import java.util.List;

/**
 * Clears repo.account-signals after the change commits, so a read between the clear and the commit cannot put the
 * erased data back. The cache is in Redis, shared by every pod, so one clear is enough.
 */
@ApplicationScoped
public class RedisSignalsCache implements SignalsCache {

    private final CacheInvalidator invalidator;
    private final TransactionSynchronizationRegistry transactions;

    @Inject
    public RedisSignalsCache(CacheInvalidator invalidator, TransactionSynchronizationRegistry transactions) {
        this.invalidator = invalidator;
        this.transactions = transactions;
    }

    @Override
    public void evictAfterCommit(Collection<Long> externalAccountIds) {
        List<Long> ids = List.copyOf(externalAccountIds);
        if (ids.isEmpty()) {
            return;
        }
        if (transactions.getTransactionStatus() != Status.STATUS_ACTIVE) {
            ids.forEach(id -> invalidator.invalidate(NAME, id));
            return;
        }
        transactions.registerInterposedSynchronization(new Synchronization() {
            @Override
            public void beforeCompletion() {
            }

            @Override
            public void afterCompletion(int status) {
                if (status == Status.STATUS_COMMITTED) {
                    ids.forEach(id -> invalidator.invalidate(NAME, id));
                }
            }
        });
    }
}
