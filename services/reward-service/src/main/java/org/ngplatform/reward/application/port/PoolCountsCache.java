package org.ngplatform.reward.application.port;

import java.util.UUID;

/** reward.pool-counts (LLD 23.6: Caffeine, 30 seconds, funder dashboards only). */
public interface PoolCountsCache {

    String NAME = "reward.pool-counts";

    void evictAfterCommit(UUID poolId);
}
