package org.ngplatform.contribution.domain;

/** What a verifier decides about the current version (LLD 23.3). */
public enum AttestationDecision {
    ATTEST, REJECT, REQUEST_CHANGES
}
