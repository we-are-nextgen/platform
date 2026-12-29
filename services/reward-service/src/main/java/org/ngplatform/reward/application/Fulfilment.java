package org.ngplatform.reward.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.reward.application.events.RewardEvents;
import org.ngplatform.reward.application.port.Funding;
import org.ngplatform.reward.application.port.PoolCountsCache;
import org.ngplatform.reward.application.port.Rewards;
import org.ngplatform.reward.domain.CodePool;
import org.ngplatform.reward.domain.FundingCommitment;
import org.ngplatform.reward.domain.FundingMethod;
import org.ngplatform.reward.domain.HoldReason;
import org.ngplatform.reward.domain.PoolCounts;
import org.ngplatform.reward.domain.Reward;
import org.ngplatform.reward.domain.RewardCode;
import org.ngplatform.reward.domain.RewardState;
import org.ngplatform.reward.domain.Transition;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * The steps every use case shares, inside the caller's transaction: recording a transition with its event, and
 * releasing a reward (LLD 23.6): a CODE_POOL reward gets the code that expires first but is still usable, taken with
 * SELECT … FOR UPDATE SKIP LOCKED; a FUNDER_DELIVERS reward waits for the funder's delivery report.
 */
@ApplicationScoped
public class Fulfilment {

    /** History reason of a reward fulfilled because the fulfilment period ended, not by the contributor. */
    public static final String PERIOD_ENDED = "FULFILMENT_PERIOD_ENDED";

    private static final Logger LOG = Logger.getLogger(Fulfilment.class);

    private final Funding funding;
    private final Rewards rewards;
    private final Outbox outbox;
    private final PoolCountsCache poolCounts;
    private final Clock clock;

    @Inject
    public Fulfilment(Funding funding, Rewards rewards, @PlatformModule("reward") Outbox outbox,
                      PoolCountsCache poolCounts, Clock clock) {
        this.funding = funding;
        this.rewards = rewards;
        this.outbox = outbox;
        this.poolCounts = poolCounts;
        this.clock = clock;
    }

    public OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }

    /** Saves the reward and, for each transition, its history row and event. */
    public void record(Reward r, Optional<Transition> t, UUID actor, String reason) {
        rewards.update(r);
        t.ifPresent(x -> transitioned(r, x, actor, reason));
    }

    /** History and event of one transition; the reward is already saved. */
    public void transitioned(Reward r, Transition t, UUID actor, String reason) {
        rewards.history(r.id(), t.from() == null ? null : t.from().name(), t.to().name(), actor, reason, now());
        if (r.isAllocation()) {
            return; // bootcamp seats: bootcamp-service keeps the allocation; the reward events need a contribution
        }
        switch (t.to()) {
            case HELD -> outbox.publish(RewardEvents.HELD, r.id(), new RewardEvents.RewardHeld(r.id(),
                    r.contributorId(), r.holds().stream().map(HoldReason::name).sorted().toList()));
            case EARNED -> {
                if (t.from() == RewardState.HELD) {
                    outbox.publish(RewardEvents.RELEASED, r.id(),
                            new RewardEvents.RewardReleased(r.id(), r.contributorId()));
                }
            }
            case DELIVERED -> outbox.publish(RewardEvents.DELIVERED, r.id(), new RewardEvents.RewardDelivered(
                    r.id(), r.contributorId(), r.contributionId(), r.type().name(), r.method().name()));
            case FULFILLED -> outbox.publish(RewardEvents.FULFILLED, r.id(),
                    new RewardEvents.RewardFulfilled(r.id(), r.contributorId(), !PERIOD_ENDED.equals(reason)));
            case WITHDRAWN -> outbox.publish(RewardEvents.WITHDRAWN, r.id(),
                    new RewardEvents.RewardWithdrawn(r.id(), r.contributorId(), reason));
            default -> {
                // PROBLEM is published by the use case, which knows the reason; EXPIRED has no event
            }
        }
    }

    /**
     * Delivers an EARNED CODE_POOL reward if a usable code is left. The reward must be locked. Returns false when the
     * pool has no usable code: the reward stays EARNED and the funder is told the pool is low.
     */
    public boolean tryAssignCode(Reward r, FundingCommitment c) {
        if (r.state() != RewardState.EARNED && r.state() != RewardState.PROBLEM || c.method() != FundingMethod.CODE_POOL) {
            return false;
        }
        CodePool pool = funding.pool(c.poolId()).orElseThrow();
        OffsetDateTime now = now();
        Optional<RewardCode> code = funding.lockNextAvailable(pool.id(), pool.minimumExpiry(now));
        if (code.isEmpty()) {
            LOG.infof("Reward %s waits for a code: pool %s has no usable code", r.id(), pool.id());
            checkPool(c, pool);
            return false;
        }
        funding.assignCode(code.get().id(), r.id());
        Transition t = r.deliver(now);
        record(r, Optional.of(t), null, null);
        checkPool(c, pool);
        return true;
    }

    /** After HELD ends or a reward is earned: deliver at once when its pool has a code. */
    public void release(Reward r) {
        if (r.state() != RewardState.EARNED || r.method() != FundingMethod.CODE_POOL) {
            return;
        }
        tryAssignCode(r, funding.commitment(r.commitmentId()).orElseThrow());
    }

    /**
     * RewardCodePoolLow, once per low period: when usable codes fall below the rewards still owed. The period ends
     * when the funder tops the pool up.
     */
    public void checkPool(FundingCommitment c, CodePool pool) {
        PoolCounts counts = funding.counts(pool.id(), pool.minimumExpiry(now()), c.quantity());
        poolCounts.evictAfterCommit(pool.id());
        if (counts.low() && pool.lowSince() == null && c.committed()) {
            funding.poolLowSince(pool.id(), now());
            outbox.publish(RewardEvents.CODE_POOL_LOW, pool.id(), new RewardEvents.RewardCodePoolLow(pool.id(),
                    c.id(), c.funderOrganisationId(), c.projectId(), counts.available(), counts.openDemand()));
        } else if (!counts.low() && pool.lowSince() != null) {
            funding.poolLowSince(pool.id(), null);
        }
    }
}
