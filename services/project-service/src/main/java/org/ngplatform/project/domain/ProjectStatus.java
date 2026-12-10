package org.ngplatform.project.domain;

/** Project states (LLD 23.2 state machine). */
public enum ProjectStatus {
    DRAFT, IN_REVIEW, OPEN, IN_PROGRESS, PAUSED, COMPLETED, ABANDONED
}
