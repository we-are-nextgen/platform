package org.ngplatform.reward.domain;

import org.ngplatform.platform.errors.Errors;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * A funder's commitment to one reward offer (LLD 23.6). COMMITTED when the pool covers the quantity (CODE_POOL) or
 * the funder accepts the obligation (FUNDER_DELIVERS). Its quantity equals the offer's: one funder per offer (#45).
 */
public class FundingCommitment {

    private final UUID id;
    private final UUID projectId;
    private final UUID rewardOfferId;
    private final UUID milestoneId;
    private final UUID funderOrganisationId;
    private final RewardType type;
    private final int quantity;
    private final FundingMethod method;
    private final UUID poolId;
    private final OffsetDateTime createdAt;
    private CommitmentStatus status;
    private UUID acceptedBy;
    private OffsetDateTime acceptedAt;
    private long version;

    public FundingCommitment(UUID id, UUID projectId, UUID rewardOfferId, UUID milestoneId, UUID funderOrganisationId,
                             RewardType type, int quantity, FundingMethod method, CommitmentStatus status,
                             UUID acceptedBy, OffsetDateTime acceptedAt, UUID poolId, long version,
                             OffsetDateTime createdAt) {
        this.id = Objects.requireNonNull(id);
        this.projectId = Objects.requireNonNull(projectId);
        this.rewardOfferId = Objects.requireNonNull(rewardOfferId);
        this.milestoneId = milestoneId;
        this.funderOrganisationId = Objects.requireNonNull(funderOrganisationId);
        this.type = Objects.requireNonNull(type);
        this.quantity = quantity;
        this.method = Objects.requireNonNull(method);
        this.status = Objects.requireNonNull(status);
        this.acceptedBy = acceptedBy;
        this.acceptedAt = acceptedAt;
        this.poolId = poolId;
        this.version = version;
        this.createdAt = createdAt;
    }

    /** A new commitment for the offer; a CODE_POOL commitment gets its pool at once. */
    public static FundingCommitment open(UUID id, RewardOffer offer, FundingMethod method, UUID poolId,
                                         OffsetDateTime now) {
        return new FundingCommitment(id, offer.projectId(), offer.id(), offer.milestoneId(),
                offer.funderOrganisationId(), offer.type(), offer.quantity(), method, CommitmentStatus.PENDING, null,
                null, method == FundingMethod.CODE_POOL ? poolId : null, 0, now);
    }

    /** PENDING -> COMMITTED once the pool covers the quantity; false when nothing changed. */
    public boolean coveredByPool(int usableCodes) {
        if (method != FundingMethod.CODE_POOL || status != CommitmentStatus.PENDING || usableCodes < quantity) {
            return false;
        }
        status = CommitmentStatus.COMMITTED;
        return true;
    }

    /** FUNDER_DELIVERS: the funder's owner accepts the obligation (step-up). */
    public void acceptObligation(UUID by, OffsetDateTime at) {
        if (method != FundingMethod.FUNDER_DELIVERS || status != CommitmentStatus.PENDING) {
            throw Errors.conflict(RewardErrors.COMMITMENT_LOCKED,
                    "Only a pending commitment the funder delivers can be accepted");
        }
        status = CommitmentStatus.COMMITTED;
        acceptedBy = by;
        acceptedAt = at;
    }

    /** Any state -> WITHDRAWN; returns the state it had. */
    public CommitmentStatus withdraw() {
        CommitmentStatus before = status;
        status = CommitmentStatus.WITHDRAWN;
        return before;
    }

    public boolean committed() {
        return status == CommitmentStatus.COMMITTED;
    }

    public UUID id() { return id; }
    public UUID projectId() { return projectId; }
    public UUID rewardOfferId() { return rewardOfferId; }
    public UUID milestoneId() { return milestoneId; }
    public UUID funderOrganisationId() { return funderOrganisationId; }
    public RewardType type() { return type; }
    public int quantity() { return quantity; }
    public FundingMethod method() { return method; }
    public CommitmentStatus status() { return status; }
    public UUID acceptedBy() { return acceptedBy; }
    public OffsetDateTime acceptedAt() { return acceptedAt; }
    public UUID poolId() { return poolId; }
    public long version() { return version; }
    public OffsetDateTime createdAt() { return createdAt; }
}
