package org.ngplatform.reward.application.port;

import org.ngplatform.reward.domain.CodePool;
import org.ngplatform.reward.domain.FundingCommitment;
import org.ngplatform.reward.domain.PoolCounts;
import org.ngplatform.reward.domain.RewardCode;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Funding commitments, code pools and codes (LLD 23.6). lock* methods take a row lock until the transaction ends. */
public interface Funding {

    Optional<FundingCommitment> commitment(UUID id);

    Optional<FundingCommitment> lockCommitment(UUID id);

    Optional<FundingCommitment> liveCommitmentForOffer(UUID offerId);

    /** The project's commitments, optionally only those of some funders, by creation. */
    List<FundingCommitment> commitmentsOfProject(UUID projectId, Collection<UUID> funders, UUID after, int limit);

    /**
     * COMMITTED commitments that can pay for a contribution, locked, in coverage order (#45): offers on the
     * contribution's milestone first, then offers on the whole project, oldest first.
     */
    List<FundingCommitment> lockCoveringCandidates(UUID projectId, UUID milestoneId);

    /** Rewards on the commitment that still count against its quantity (all but WITHDRAWN). */
    int rewardsOn(UUID commitmentId);

    void insert(FundingCommitment c);

    void update(FundingCommitment c);

    Optional<CodePool> pool(UUID poolId);

    void insertPool(CodePool pool);

    void poolLowSince(UUID poolId, OffsetDateTime since);

    /** Stores the code; false when the pool already has it (same fingerprint). */
    boolean insertCode(RewardCode code);

    Optional<RewardCode> code(UUID poolId, UUID codeId);

    void revokeCode(UUID codeId);

    void revokeAvailableCodes(UUID poolId);

    /** The available code that expires first but not before minExpiry, locked with SKIP LOCKED. */
    Optional<RewardCode> lockNextAvailable(UUID poolId, OffsetDateTime minExpiry);

    void assignCode(UUID codeId, UUID rewardId);

    Optional<RewardCode> assignedTo(UUID rewardId);

    int usableCodes(UUID poolId, OffsetDateTime minExpiry);

    PoolCounts counts(UUID poolId, OffsetDateTime minExpiry, int quantity);
}
