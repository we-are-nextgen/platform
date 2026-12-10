package org.ngplatform.project.domain;

import org.ngplatform.platform.errors.Errors;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/**
 * What a funder offers for the project or one milestone. reward-service commits it (RewardCommitted) once the
 * funder has supplied the codes; a project opens only when every live offer is COMMITTED (LLD 23.2).
 */
public class RewardOffer {

    private final UUID id;
    private final UUID projectId;
    private final UUID milestoneId;
    private final RewardType type;
    private final UUID funderOrganisationId;
    private final BigDecimal approxValue;
    private final String currency;
    private final int quantity;
    private OfferStatus status;

    public RewardOffer(UUID id, UUID projectId, UUID milestoneId, RewardType type, UUID funderOrganisationId,
                       BigDecimal approxValue, String currency, int quantity, OfferStatus status) {
        this.id = Objects.requireNonNull(id);
        this.projectId = Objects.requireNonNull(projectId);
        this.milestoneId = milestoneId;
        this.type = Objects.requireNonNull(type);
        this.funderOrganisationId = Objects.requireNonNull(funderOrganisationId);
        this.approxValue = approxValue;
        this.currency = currency;
        this.quantity = quantity;
        this.status = status;
    }

    public static RewardOffer offer(UUID id, UUID projectId, UUID milestoneId, RewardType type,
                                    UUID funderOrganisationId, BigDecimal approxValue, String currency,
                                    int quantity) {
        return new RewardOffer(id, projectId, milestoneId, type, funderOrganisationId, approxValue, currency,
                quantity, OfferStatus.OFFERED);
    }

    /** RewardCommitted; repeats are harmless. */
    public boolean commit() {
        if (status == OfferStatus.COMMITTED) {
            return false;
        }
        status = OfferStatus.COMMITTED;
        return true;
    }

    /** RewardCommitmentWithdrawn: the offer stays visible as WITHDRAWN. */
    public boolean withdraw() {
        if (status == OfferStatus.WITHDRAWN) {
            return false;
        }
        status = OfferStatus.WITHDRAWN;
        return true;
    }

    /** A committed offer is held by reward-service; the funder withdraws it there first. */
    public void requireDeletable() {
        if (status == OfferStatus.COMMITTED) {
            throw Errors.conflict(ProjectErrors.INVALID_PROJECT_STATE,
                    "The offer is committed; the funder withdraws the commitment in reward-service first");
        }
    }

    public UUID id() { return id; }
    public UUID projectId() { return projectId; }
    public UUID milestoneId() { return milestoneId; }
    public RewardType type() { return type; }
    public UUID funderOrganisationId() { return funderOrganisationId; }
    public BigDecimal approxValue() { return approxValue; }
    public String currency() { return currency; }
    public int quantity() { return quantity; }
    public OfferStatus status() { return status; }
}
