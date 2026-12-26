package org.ngplatform.contribution.domain;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/** A dispute about a verified contribution; trust-safety-service decides it as a case (LLD 23.3). */
public record Dispute(UUID id, UUID contributionId, UUID raisedBy, String reason, DisputeStatus status,
                      UUID caseId, OffsetDateTime resolvedAt, OffsetDateTime createdAt) {

    public Dispute {
        Objects.requireNonNull(id);
        Objects.requireNonNull(contributionId);
        Objects.requireNonNull(raisedBy);
        Objects.requireNonNull(status);
    }

    public static Dispute open(UUID id, UUID contributionId, UUID raisedBy, String reason, OffsetDateTime now) {
        return new Dispute(id, contributionId, raisedBy, reason, DisputeStatus.OPEN, null, null, now);
    }

    public boolean isOpen() {
        return status == DisputeStatus.OPEN;
    }

    /** DisputeResolved: UPHELD (the complaint stands) or DISMISSED. */
    public Dispute resolved(boolean upheld, UUID caseId, OffsetDateTime at) {
        return new Dispute(id, contributionId, raisedBy, reason, upheld ? DisputeStatus.UPHELD : DisputeStatus.DISMISSED,
                caseId, at, createdAt);
    }
}
