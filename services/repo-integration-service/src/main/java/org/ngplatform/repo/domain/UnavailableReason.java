package org.ngplatform.repo.domain;

/** Why an item could not be read (decided 2026-12-27 on PR #23). */
public enum UnavailableReason {
    /** No such item in the repository. */
    NOT_FOUND,
    /** The installation no longer reaches the repository. */
    ACCESS_LOST,
    /** The repository ID names no linked repository, or one linked to another project. */
    NOT_LINKED,
    /** The reference does not have the form of its kind. */
    INVALID_REFERENCE
}
