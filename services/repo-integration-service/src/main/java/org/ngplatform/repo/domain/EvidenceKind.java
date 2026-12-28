package org.ngplatform.repo.domain;

/**
 * Kinds of repository evidence (contracts/asyncapi.yaml, RepositoryEvidenceFetched). Contributions ask for
 * PULL_REQUEST, REVIEW, COMMIT_RANGE and ISSUE; COMMIT comes only from push webhooks.
 */
public enum EvidenceKind {
    PULL_REQUEST, REVIEW, COMMIT, COMMIT_RANGE, ISSUE
}
