package org.ngplatform.trustsafety.domain;

/** Why an identity check failed (Solution Design, Identity checks: what counts as a pass). */
public enum IdentityReason {
    NO_LINKED_ACCOUNT, ACCOUNT_TOO_NEW, ACCOUNT_SUSPENDED, NO_ADULT_DECLARATION, TERMS_NOT_ACCEPTED
}
