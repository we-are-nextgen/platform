package org.ngplatform.contribution.domain;

/** Service error codes from services/contribution-service/contracts/errors.yaml. */
public final class ContributionErrors {

    public static final String CONTRIBUTION_NOT_FOUND = "CONTRIBUTION_NOT_FOUND";
    public static final String INTEGRITY_FLAG_NOT_FOUND = "INTEGRITY_FLAG_NOT_FOUND";
    public static final String NOT_PROJECT_MEMBER = "NOT_PROJECT_MEMBER";
    public static final String PROJECT_NOT_ACTIVE = "PROJECT_NOT_ACTIVE";
    public static final String INVALID_CONTRIBUTION_STATE = "INVALID_CONTRIBUTION_STATE";
    public static final String TOO_MANY_SKILLS = "TOO_MANY_SKILLS";
    public static final String SKILL_NOT_AVAILABLE = "SKILL_NOT_AVAILABLE";
    public static final String VERIFIER_NOT_ELIGIBLE = "VERIFIER_NOT_ELIGIBLE";
    public static final String SELF_ATTESTATION = "SELF_ATTESTATION";
    public static final String VERIFIER_QUOTA_REACHED = "VERIFIER_QUOTA_REACHED";
    public static final String EVIDENCE_REQUIRED = "EVIDENCE_REQUIRED";
    public static final String OUTCOME_EVIDENCE_REQUIRED = "OUTCOME_EVIDENCE_REQUIRED";
    public static final String REWARD_ALREADY_DELIVERED = "REWARD_ALREADY_DELIVERED";
    public static final String SUBMISSION_RATE_LIMITED = "SUBMISSION_RATE_LIMITED";
    public static final String DISPUTE_EXISTS = "DISPUTE_EXISTS";

    private ContributionErrors() {
    }
}
