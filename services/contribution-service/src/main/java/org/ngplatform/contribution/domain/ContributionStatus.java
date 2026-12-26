package org.ngplatform.contribution.domain;

/** Contribution states (LLD 23.3 state machine). */
public enum ContributionStatus {
    SUBMITTED, CHANGES_REQUESTED, VERIFIED, REJECTED, DISPUTED, WITHDRAWN
}
