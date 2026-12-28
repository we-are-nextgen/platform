package org.ngplatform.repo.domain;

/** LLD 23.5: a linked repository is LINKED, UNLINKED by its owner or a closed project, or ACCESS_LOST on GitHub. */
public enum LinkStatus {
    LINKED, UNLINKED, ACCESS_LOST
}
