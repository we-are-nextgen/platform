package org.ngplatform.reward.domain;

import org.junit.jupiter.api.Test;
import org.ngplatform.platform.errors.PlatformException;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RewardTest {

    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-29T10:00:00Z");

    static FundingCommitment commitment(FundingMethod method) {
        RewardOffer offer = new RewardOffer(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null,
                RewardType.VOUCHER, UUID.randomUUID(), 2, false);
        return FundingCommitment.open(UUID.randomUUID(), offer, method, UUID.randomUUID(), NOW);
    }

    static Reward earned() {
        return Reward.earn(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                commitment(FundingMethod.CODE_POOL), NOW);
    }

    @Test
    void earnedRewardIsHeldAndReleasedOnlyWhenEveryHoldEnds() {
        Reward r = earned();
        assertEquals(Optional.of(new Transition(RewardState.EARNED, RewardState.HELD)), r.hold(HoldReason.IDENTITY));
        assertEquals(Optional.empty(), r.hold(HoldReason.DISPUTE));
        assertEquals(Set.of(HoldReason.IDENTITY, HoldReason.DISPUTE), r.holds());
        assertEquals(Optional.empty(), r.endHold(HoldReason.IDENTITY));
        assertEquals(RewardState.HELD, r.state());
        assertEquals(Optional.of(new Transition(RewardState.HELD, RewardState.EARNED)),
                r.endHold(HoldReason.DISPUTE));
        assertTrue(r.holds().isEmpty());
    }

    @Test
    void heldRewardCannotBeDelivered() {
        Reward r = earned();
        r.hold(HoldReason.IDENTITY);
        PlatformException e = assertThrows(PlatformException.class, () -> r.deliver(NOW));
        assertEquals(RewardErrors.REWARD_HELD, e.code());
    }

    @Test
    void deliveredRewardIsFulfilledOrHasAProblemThenIsDeliveredAgain() {
        Reward r = earned();
        assertEquals(new Transition(RewardState.EARNED, RewardState.DELIVERED), r.deliver(NOW));
        assertEquals(new Transition(RewardState.DELIVERED, RewardState.PROBLEM), r.reportProblem());
        assertEquals(new Transition(RewardState.PROBLEM, RewardState.DELIVERED), r.deliver(NOW.plusDays(1)));
        assertEquals(new Transition(RewardState.DELIVERED, RewardState.FULFILLED), r.fulfil(NOW.plusDays(2)));
        assertEquals(NOW.plusDays(2), r.fulfilledAt());
    }

    @Test
    void onlyDeliveredRewardsAreConfirmed() {
        PlatformException e = assertThrows(PlatformException.class, () -> earned().fulfil(NOW));
        assertEquals(RewardErrors.INVALID_REWARD_STATE, e.code());
    }

    @Test
    void withdrawalOnlyBeforeDelivery() {
        Reward held = earned();
        held.hold(HoldReason.DISPUTE);
        assertEquals(Optional.of(new Transition(RewardState.HELD, RewardState.WITHDRAWN)), held.withdraw());
        assertTrue(held.holds().isEmpty());
        Reward delivered = earned();
        delivered.deliver(NOW);
        assertEquals(Optional.empty(), delivered.withdraw());
        assertEquals(RewardState.DELIVERED, delivered.state());
    }

    @Test
    void deliveredRewardIsNoLongerHeldByADispute() {
        Reward r = earned();
        r.deliver(NOW);
        assertEquals(Optional.empty(), r.hold(HoldReason.DISPUTE));
        assertEquals(RewardState.DELIVERED, r.state());
    }

    @Test
    void firstRevealIsKept() {
        Reward r = earned();
        r.deliver(NOW);
        r.revealed(NOW.plusHours(1));
        r.revealed(NOW.plusHours(2));
        assertEquals(NOW.plusHours(1), r.revealedAt());
    }

    @Test
    void codePoolCommitmentIsCommittedOnceThePoolCoversTheQuantity() {
        FundingCommitment c = commitment(FundingMethod.CODE_POOL);
        assertEquals(false, c.coveredByPool(1));
        assertEquals(true, c.coveredByPool(2));
        assertEquals(false, c.coveredByPool(3));
        assertEquals(CommitmentStatus.COMMITTED, c.status());
        PlatformException e = assertThrows(PlatformException.class, () -> c.acceptObligation(UUID.randomUUID(), NOW));
        assertEquals(RewardErrors.COMMITMENT_LOCKED, e.code());
    }

    @Test
    void funderDeliversCommitmentIsCommittedByAcceptingTheObligation() {
        FundingCommitment c = commitment(FundingMethod.FUNDER_DELIVERS);
        assertEquals(null, c.poolId());
        assertEquals(false, c.coveredByPool(10));
        UUID owner = UUID.randomUUID();
        c.acceptObligation(owner, NOW);
        assertEquals(CommitmentStatus.COMMITTED, c.status());
        assertEquals(owner, c.acceptedBy());
        assertEquals(CommitmentStatus.COMMITTED, c.withdraw());
        assertEquals(CommitmentStatus.WITHDRAWN, c.status());
    }

    @Test
    void poolIsLowWhenUsableCodesAreFewerThanRewardsOwed() {
        assertTrue(new PoolCounts(1, 0, 0, 0, 2).low());
        assertEquals(false, new PoolCounts(2, 0, 0, 1, 2).low());
    }
}
