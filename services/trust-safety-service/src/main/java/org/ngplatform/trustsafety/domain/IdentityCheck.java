package org.ngplatform.trustsafety.domain;

import org.ngplatform.platform.errors.Errors;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * The person's GitHub identity check, one per person: PASSED, FAILED with reasons, or IN_REVIEW after the person
 * asked a moderator to look at a failure (decided on #52). Keeps the status, the GitHub account's numeric ID and the
 * date of the adult declaration; no documents (Solution Design, Identity checks).
 */
public final class IdentityCheck {

    public static final String PROVIDER = "GITHUB";

    private final UUID id;
    private final UUID personId;
    private Long externalAccountId;
    private IdentityStatus status;
    private List<IdentityReason> reasons;
    private OffsetDateTime adultDeclaredAt;
    private OffsetDateTime checkedAt;
    private UUID caseId;
    private long version;

    public IdentityCheck(UUID id, UUID personId, Long externalAccountId, IdentityStatus status,
                         List<IdentityReason> reasons, OffsetDateTime adultDeclaredAt, OffsetDateTime checkedAt,
                         UUID caseId, long version) {
        this.id = id;
        this.personId = personId;
        this.externalAccountId = externalAccountId;
        this.status = status;
        this.reasons = List.copyOf(reasons);
        this.adultDeclaredAt = adultDeclaredAt;
        this.checkedAt = checkedAt;
        this.caseId = caseId;
        this.version = version;
    }

    /** A first check, or a new run after a failure. */
    public static IdentityCheck run(UUID id, UUID personId, IdentityInputs in, List<IdentityReason> failures,
                                    OffsetDateTime now) {
        return new IdentityCheck(id, personId, in.githubAccountId(),
                failures.isEmpty() ? IdentityStatus.PASSED : IdentityStatus.FAILED, failures, in.adultDeclaredAt(),
                now, null, 0);
    }

    /** Runs again; only a FAILED check whose waiting period has passed (IDENTITY_CHECK_COOLDOWN otherwise). */
    public void rerun(IdentityInputs in, List<IdentityReason> failures, Duration retryAfter, OffsetDateTime now) {
        requireRetryable(retryAfter, now);
        this.externalAccountId = in.githubAccountId();
        this.status = failures.isEmpty() ? IdentityStatus.PASSED : IdentityStatus.FAILED;
        this.reasons = List.copyOf(failures);
        this.adultDeclaredAt = in.adultDeclaredAt();
        this.checkedAt = now;
        this.caseId = null;
        version++;
    }

    public void requireRetryable(Duration retryAfter, OffsetDateTime now) {
        if (status == IdentityStatus.PASSED) {
            throw Errors.conflict(TrustSafetyErrors.IDENTITY_CHECK_EXISTS, "Your identity check has passed");
        }
        if (status == IdentityStatus.IN_REVIEW) {
            throw Errors.conflict(TrustSafetyErrors.IDENTITY_CHECK_EXISTS, "A moderator is reviewing your check");
        }
        OffsetDateTime after = retryAfter(retryAfter);
        if (after != null && after.isAfter(now)) {
            throw Errors.rateLimited(TrustSafetyErrors.IDENTITY_CHECK_COOLDOWN,
                    (int) Math.max(1, Duration.between(now, after).toSeconds()), "Retry after " + after);
        }
    }

    /** A FAILED check goes to a moderator; INVALID_IDENTITY_CHECK_STATE otherwise. */
    public void requestReview(UUID caseId) {
        if (status != IdentityStatus.FAILED) {
            throw Errors.conflict(TrustSafetyErrors.INVALID_IDENTITY_CHECK_STATE, "Only a failed check is reviewed");
        }
        this.status = IdentityStatus.IN_REVIEW;
        this.caseId = caseId;
        version++;
    }

    /** The moderator's decision on the IDENTITY case: PASSED, or FAILED with the earlier reasons. */
    public void decide(boolean passed, OffsetDateTime now) {
        this.status = passed ? IdentityStatus.PASSED : IdentityStatus.FAILED;
        if (passed) {
            this.reasons = List.of();
        }
        this.checkedAt = now;
        version++;
    }

    /** When a FAILED check may run again; null otherwise. */
    public OffsetDateTime retryAfter(Duration wait) {
        return status == IdentityStatus.FAILED ? checkedAt.plus(wait) : null;
    }

    public boolean passed() { return status == IdentityStatus.PASSED; }
    public UUID id() { return id; }
    public UUID personId() { return personId; }
    public Long externalAccountId() { return externalAccountId; }
    public IdentityStatus status() { return status; }
    public List<IdentityReason> reasons() { return reasons; }
    public OffsetDateTime adultDeclaredAt() { return adultDeclaredAt; }
    public OffsetDateTime checkedAt() { return checkedAt; }
    public UUID caseId() { return caseId; }
    public long version() { return version; }
}
