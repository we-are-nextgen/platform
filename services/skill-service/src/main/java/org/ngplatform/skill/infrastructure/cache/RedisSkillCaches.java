package org.ngplatform.skill.infrastructure.cache;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.TransactionSynchronizationRegistry;
import org.ngplatform.platform.cache.CacheInvalidator;
import org.ngplatform.skill.application.port.SkillCaches;

import java.util.UUID;

/**
 * Clears skill.taxonomy and skill.person-skills after the change commits, so a read between the clear and the commit
 * cannot put the old value back. Both caches are in Redis, shared by every pod, so one clear is enough.
 */
@ApplicationScoped
public class RedisSkillCaches implements SkillCaches {

    private final CacheInvalidator invalidator;
    private final TransactionSynchronizationRegistry transactions;

    @Inject
    public RedisSkillCaches(CacheInvalidator invalidator, TransactionSynchronizationRegistry transactions) {
        this.invalidator = invalidator;
        this.transactions = transactions;
    }

    @Override
    public void evictTaxonomyAfterCommit() {
        afterCommit(() -> invalidator.invalidateAll(TAXONOMY));
    }

    @Override
    public void evictPersonAfterCommit(UUID personId) {
        afterCommit(() -> invalidator.invalidate(PERSON_SKILLS, personId));
    }

    private void afterCommit(Runnable clear) {
        if (transactions.getTransactionStatus() != Status.STATUS_ACTIVE) {
            clear.run();
            return;
        }
        transactions.registerInterposedSynchronization(new Synchronization() {
            @Override
            public void beforeCompletion() {
            }

            @Override
            public void afterCompletion(int status) {
                if (status == Status.STATUS_COMMITTED) {
                    clear.run();
                }
            }
        });
    }
}
