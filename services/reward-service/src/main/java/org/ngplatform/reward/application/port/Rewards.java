package org.ngplatform.reward.application.port;

import org.ngplatform.reward.domain.Reward;
import org.ngplatform.reward.domain.RewardState;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Rewards, their history and the identity check read model (LLD 23.6). */
public interface Rewards {

    Optional<Reward> find(UUID id);

    Optional<Reward> lock(UUID id);

    Optional<Reward> lockByContribution(UUID contributionId);

    List<Reward> lockOpenOf(UUID personId);

    /** The contributor's rewards for contributions, newest first. */
    List<Reward> ofContributor(UUID personId, RewardState state, UUID after, int limit);

    /** EARNED rewards of the commitment that wait for a code, oldest first. */
    List<UUID> waitingForCode(UUID commitmentId, int limit);

    /** DELIVERED rewards whose fulfilment period ended: delivered by the funder, or a code seen, before the time. */
    List<UUID> fulfilmentDue(OffsetDateTime before, int limit);

    /** DELIVERED rewards whose code was never seen and expired before the time. */
    List<UUID> unclaimedExpired(OffsetDateTime before, int limit);

    /** The rewards of one bootcamp allocation. */
    List<UUID> ofAllocation(UUID allocationId);

    void insert(Reward r);

    void update(Reward r);

    void history(UUID rewardId, String from, String to, UUID actorId, String reason, OffsetDateTime at);

    boolean identityPassed(UUID personId);

    void identity(UUID personId, boolean passed, OffsetDateTime at);

    /** Erasure: the person's rewards keep counting against commitments under a pseudonym. */
    void erase(UUID personId, UUID pseudonym);
}
