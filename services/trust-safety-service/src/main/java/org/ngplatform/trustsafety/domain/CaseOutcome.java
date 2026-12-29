package org.ngplatform.trustsafety.domain;

/** How a moderator closed a case; which outcomes apply depends on the case's kind ({@link CaseKind}). */
public enum CaseOutcome {
    VETTED, REJECTED, UPHELD, DISMISSED, REPLACE_CODE, NO_ACTION, ACTION_TAKEN, CLEARED, CONFIRMED, PASSED, FAILED
}
