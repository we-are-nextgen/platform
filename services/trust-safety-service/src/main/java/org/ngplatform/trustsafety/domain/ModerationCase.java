package org.ngplatform.trustsafety.domain;

import org.ngplatform.platform.errors.Errors;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * A case in the moderation queue (LLD 23.7): OPEN, IN_REVIEW once assigned, RESOLVED with an outcome that its kind
 * allows. The subject is what the case is about, such as an organisation or a contribution; details hold what the
 * moderator needs, such as the report text or the dispute's ID.
 */
public final class ModerationCase {

    private final UUID id;
    private final CaseKind kind;
    private final CasePriority priority;
    private final String subjectType;
    private final UUID subjectId;
    private final Map<String, Object> details;
    private final OffsetDateTime openedAt;
    private CaseStatus status;
    private UUID assigneeId;
    private CaseOutcome outcome;
    private String reason;
    private UUID resolvedBy;
    private OffsetDateTime resolvedAt;
    private long version;

    public ModerationCase(UUID id, CaseKind kind, CaseStatus status, CasePriority priority, String subjectType,
                          UUID subjectId, Map<String, Object> details, UUID assigneeId, CaseOutcome outcome,
                          String reason, UUID resolvedBy, OffsetDateTime openedAt, OffsetDateTime resolvedAt,
                          long version) {
        this.id = id;
        this.kind = kind;
        this.status = status;
        this.priority = priority;
        this.subjectType = subjectType;
        this.subjectId = subjectId;
        this.details = details == null ? Map.of() : Map.copyOf(details);
        this.assigneeId = assigneeId;
        this.outcome = outcome;
        this.reason = reason;
        this.resolvedBy = resolvedBy;
        this.openedAt = openedAt;
        this.resolvedAt = resolvedAt;
        this.version = version;
    }

    public static ModerationCase open(UUID id, CaseKind kind, CasePriority priority, String subjectType,
                                      UUID subjectId, Map<String, Object> details, OffsetDateTime now) {
        return new ModerationCase(id, kind, CaseStatus.OPEN, priority, subjectType, subjectId, details, null, null,
                null, null, now, null, 0);
    }

    /** OPEN or IN_REVIEW becomes IN_REVIEW with this assignee; a resolved case cannot be reassigned. */
    public void assign(UUID assignee) {
        requireUnresolved();
        this.assigneeId = assignee;
        this.status = CaseStatus.IN_REVIEW;
        version++;
    }

    /** INVALID_CASE_STATE once resolved; INVALID_CASE_OUTCOME when the outcome does not apply to the kind. */
    public void resolve(CaseOutcome outcome, String reason, UUID moderator, OffsetDateTime now) {
        requireUnresolved();
        if (!kind.allows(outcome)) {
            throw Errors.unprocessable(TrustSafetyErrors.INVALID_CASE_OUTCOME,
                    "A %s case ends with one of %s".formatted(kind, kind.outcomes()));
        }
        this.outcome = outcome;
        this.reason = reason;
        this.resolvedBy = moderator;
        this.resolvedAt = now;
        this.status = CaseStatus.RESOLVED;
        version++;
    }

    public void requireUnresolved() {
        if (status == CaseStatus.RESOLVED) {
            throw Errors.conflict(TrustSafetyErrors.INVALID_CASE_STATE, "The case is resolved");
        }
    }

    public UUID id() { return id; }
    public CaseKind kind() { return kind; }
    public CaseStatus status() { return status; }
    public CasePriority priority() { return priority; }
    public String subjectType() { return subjectType; }
    public UUID subjectId() { return subjectId; }
    public Map<String, Object> details() { return details; }
    public UUID assigneeId() { return assigneeId; }
    public CaseOutcome outcome() { return outcome; }
    public String reason() { return reason; }
    public UUID resolvedBy() { return resolvedBy; }
    public OffsetDateTime openedAt() { return openedAt; }
    public OffsetDateTime resolvedAt() { return resolvedAt; }
    public long version() { return version; }

    /** A value of the details as a UUID, or null. */
    public UUID detailId(String key) {
        Object v = details.get(key);
        return v == null ? null : UUID.fromString(v.toString());
    }
}
