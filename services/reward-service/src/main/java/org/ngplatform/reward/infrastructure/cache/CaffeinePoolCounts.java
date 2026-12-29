package org.ngplatform.reward.infrastructure.cache;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.TransactionSynchronizationRegistry;
import org.ngplatform.platform.cache.CacheInvalidator;
import org.ngplatform.reward.application.port.PoolCountsCache;

import java.util.UUID;

/**
 * Clears this pod's reward.pool-counts entry after the change commits. Other pods' entries expire within 30 seconds,
 * which LLD 23.6 accepts for funder dashboards.
 */
@ApplicationScoped
public class CaffeinePoolCounts implements PoolCountsCache {

    private final CacheInvalidator invalidator;
    private final TransactionSynchronizationRegistry transactions;

    @Inject
    public CaffeinePoolCounts(CacheInvalidator invalidator, TransactionSynchronizationRegistry transactions) {
        this.invalidator = invalidator;
        this.transactions = transactions;
    }

    @Override
    public void evictAfterCommit(UUID poolId) {
        if (transactions.getTransactionStatus() != Status.STATUS_ACTIVE) {
            invalidator.invalidate(NAME, poolId);
            return;
        }
        transactions.registerInterposedSynchronization(new Synchronization() {
            @Override
            public void beforeCompletion() {
            }

            @Override
            public void afterCompletion(int status) {
                invalidator.invalidate(NAME, poolId);
            }
        });
    }
}
