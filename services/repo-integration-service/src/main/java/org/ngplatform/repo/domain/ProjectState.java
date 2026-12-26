package org.ngplatform.repo.domain;

/** Project states as project-service publishes them (ProjectStateChanged). */
public enum ProjectState {
    DRAFT, IN_REVIEW, OPEN, IN_PROGRESS, PAUSED, COMPLETED, ABANDONED
}
