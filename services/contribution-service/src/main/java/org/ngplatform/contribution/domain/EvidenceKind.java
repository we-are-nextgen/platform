package org.ngplatform.contribution.domain;

/** Kinds of evidence (LLD 23.3). Repository kinds are fetched and checked by repo-integration-service. */
public enum EvidenceKind {
    PULL_REQUEST, REVIEW, COMMIT_RANGE, ISSUE, LINK, FILE;

    /** Kinds repo-integration-service can fetch and match to the contributor's linked account. */
    public boolean fromRepository() {
        return this == PULL_REQUEST || this == REVIEW || this == COMMIT_RANGE;
    }
}
