package org.ngplatform.reward.domain;

/**
 * Pool figures for funder dashboards, never values. available counts only codes usable for at least the pool's
 * minimum period; openDemand is the commitment's quantity not yet covered by an assigned code.
 */
public record PoolCounts(int available, int assigned, int revoked, int expiringSoon, int openDemand) {

    /** RewardCodePoolLow: fewer usable codes than rewards still owed. */
    public boolean low() {
        return available < openDemand;
    }
}
