package org.ngplatform.contribution.domain;

/** Project states as project-service announces them (ProjectStateChanged). */
public enum ProjectState {
    DRAFT, IN_REVIEW, OPEN, IN_PROGRESS, PAUSED, COMPLETED, ABANDONED
}
