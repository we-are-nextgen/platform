package org.ngplatform.trustsafety.domain;

import org.ngplatform.platform.errors.Errors;

import java.time.OffsetDateTime;
import java.util.UUID;

/** A sanction applied within a case (LLD 23.7, decided on #52): ACTIVE until lifted or, with an until date, expired. */
public final class Sanction {

    private final UUID id;
    private final UUID caseId;
    private final SanctionSubject subjectType;
    private final UUID subjectId;
    private final SanctionType type;
    private final String reason;
    private final OffsetDateTime until;
    private final UUID appliedBy;
    private final OffsetDateTime appliedAt;
    private SanctionStatus status;
    private OffsetDateTime liftedAt;
    private String liftReason;
    private long version;

    public Sanction(UUID id, UUID caseId, SanctionSubject subjectType, UUID subjectId, SanctionType type,
                    String reason, OffsetDateTime until, SanctionStatus status, UUID appliedBy,
                    OffsetDateTime appliedAt, OffsetDateTime liftedAt, String liftReason, long version) {
        this.id = id;
        this.caseId = caseId;
        this.subjectType = subjectType;
        this.subjectId = subjectId;
        this.type = type;
        this.reason = reason;
        this.until = until;
        this.status = status;
        this.appliedBy = appliedBy;
        this.appliedAt = appliedAt;
        this.liftedAt = liftedAt;
        this.liftReason = liftReason;
        this.version = version;
    }

    public static Sanction apply(UUID id, UUID caseId, SanctionSubject subjectType, UUID subjectId, SanctionType type,
                                 String reason, OffsetDateTime until, UUID appliedBy, OffsetDateTime now) {
        return new Sanction(id, caseId, subjectType, subjectId, type, reason, until, SanctionStatus.ACTIVE, appliedBy,
                now, null, null, 0);
    }

    /** By a moderator or an upheld appeal; INVALID_SANCTION_STATE when it already ended. */
    public void lift(String reason, OffsetDateTime now) {
        requireActive();
        this.status = SanctionStatus.LIFTED;
        this.liftedAt = now;
        this.liftReason = reason;
        version++;
    }

    /** The until date passed. */
    public void expire(OffsetDateTime now) {
        requireActive();
        if (until == null || until.isAfter(now)) {
            throw Errors.conflict(TrustSafetyErrors.INVALID_SANCTION_STATE, "The sanction has not expired");
        }
        this.status = SanctionStatus.EXPIRED;
        this.liftedAt = now;
        this.liftReason = "Expired";
        version++;
    }

    public void requireActive() {
        if (status != SanctionStatus.ACTIVE) {
            throw Errors.conflict(TrustSafetyErrors.INVALID_SANCTION_STATE, "The sanction is " + status);
        }
    }

    public boolean active() { return status == SanctionStatus.ACTIVE; }
    public UUID id() { return id; }
    public UUID caseId() { return caseId; }
    public SanctionSubject subjectType() { return subjectType; }
    public UUID subjectId() { return subjectId; }
    public SanctionType type() { return type; }
    public String reason() { return reason; }
    public OffsetDateTime until() { return until; }
    public SanctionStatus status() { return status; }
    public UUID appliedBy() { return appliedBy; }
    public OffsetDateTime appliedAt() { return appliedAt; }
    public OffsetDateTime liftedAt() { return liftedAt; }
    public String liftReason() { return liftReason; }
    public long version() { return version; }
}
