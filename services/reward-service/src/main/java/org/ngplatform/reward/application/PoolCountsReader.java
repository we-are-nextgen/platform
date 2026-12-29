package org.ngplatform.reward.application;

import io.quarkus.cache.CacheResult;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.reward.application.port.Funding;
import org.ngplatform.reward.application.port.PoolCountsCache;
import org.ngplatform.reward.domain.CodePool;
import org.ngplatform.reward.domain.FundingCommitment;
import org.ngplatform.reward.domain.PoolCounts;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Pool counts for funder dashboards, cached 30 seconds per pod (LLD 23.6). Reward state is never cached. */
@ApplicationScoped
public class PoolCountsReader {

    private final Funding funding;
    private final Clock clock;

    @Inject
    public PoolCountsReader(Funding funding, Clock clock) {
        this.funding = funding;
        this.clock = clock;
    }

    @CacheResult(cacheName = PoolCountsCache.NAME)
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public PoolCounts counts(UUID poolId) {
        CodePool pool = funding.pool(poolId).orElseThrow();
        FundingCommitment c = funding.commitment(pool.commitmentId()).orElseThrow();
        return funding.counts(poolId, pool.minimumExpiry(OffsetDateTime.now(clock)), c.quantity());
    }
}
