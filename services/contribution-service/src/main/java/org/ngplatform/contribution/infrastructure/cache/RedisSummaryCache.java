package org.ngplatform.contribution.infrastructure.cache;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.TransactionSynchronizationRegistry;
import org.ngplatform.contribution.application.ContributionSummaries;
import org.ngplatform.contribution.application.port.SummaryCache;
import org.ngplatform.platform.cache.CacheInvalidator;

import java.util.UUID;

/**
 * Clears contribution.person-summary after the change commits, so a read between the clear and the commit cannot
 * put the old counts back. The cache is in Redis, shared by every pod, so one clear is enough.
 */
@ApplicationScoped
public class RedisSummaryCache implements SummaryCache {

    private final CacheInvalidator invalidator;
    private final TransactionSynchronizationRegistry transactions;

    @Inject
    public RedisSummaryCache(CacheInvalidator invalidator, TransactionSynchronizationRegistry transactions) {
        this.invalidator = invalidator;
        this.transactions = transactions;
    }

    @Override
    public void evictAfterCommit(UUID personId) {
        if (transactions.getTransactionStatus() != Status.STATUS_ACTIVE) {
            invalidator.invalidate(ContributionSummaries.CACHE, personId);
            return;
        }
        transactions.registerInterposedSynchronization(new Synchronization() {
            @Override
            public void beforeCompletion() {
            }

            @Override
            public void afterCompletion(int status) {
                if (status == Status.STATUS_COMMITTED) {
                    invalidator.invalidate(ContributionSummaries.CACHE, personId);
                }
            }
        });
    }
}
