package org.ngplatform.repo.domain;

/** The state of a repository item as GitHub reports it; UNAVAILABLE when it could not be read. */
public enum EvidenceState {
    OPEN, MERGED, CLOSED, APPROVED, COMMITTED, UNAVAILABLE
}
