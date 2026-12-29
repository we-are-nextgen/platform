package org.ngplatform.trustsafety.domain;

/** Service error codes of contracts/errors.yaml (LLD 23.7). */
public final class TrustSafetyErrors {

    public static final String CASE_NOT_FOUND = "CASE_NOT_FOUND";
    public static final String SANCTION_NOT_FOUND = "SANCTION_NOT_FOUND";
    public static final String IDENTITY_CHECK_NOT_FOUND = "IDENTITY_CHECK_NOT_FOUND";
    public static final String INVALID_CASE_STATE = "INVALID_CASE_STATE";
    public static final String INVALID_SANCTION_STATE = "INVALID_SANCTION_STATE";
    public static final String INVALID_IDENTITY_CHECK_STATE = "INVALID_IDENTITY_CHECK_STATE";
    public static final String APPEAL_EXISTS = "APPEAL_EXISTS";
    public static final String IDENTITY_CHECK_EXISTS = "IDENTITY_CHECK_EXISTS";
    public static final String APPEAL_REVIEWER_NOT_ALLOWED = "APPEAL_REVIEWER_NOT_ALLOWED";
    public static final String INVALID_CASE_OUTCOME = "INVALID_CASE_OUTCOME";
    public static final String REPORT_RATE_LIMITED = "REPORT_RATE_LIMITED";
    public static final String IDENTITY_CHECK_COOLDOWN = "IDENTITY_CHECK_COOLDOWN";

    private TrustSafetyErrors() {
    }
}
