package org.ngplatform.project.domain;

/** Service error codes from services/project-service/contracts/errors.yaml. */
public final class ProjectErrors {

    public static final String PROJECT_NOT_FOUND = "PROJECT_NOT_FOUND";
    public static final String MILESTONE_NOT_FOUND = "MILESTONE_NOT_FOUND";
    public static final String REWARD_OFFER_NOT_FOUND = "REWARD_OFFER_NOT_FOUND";
    public static final String APPLICATION_NOT_FOUND = "APPLICATION_NOT_FOUND";
    public static final String MEMBER_NOT_FOUND = "MEMBER_NOT_FOUND";
    public static final String PROJECT_INCOMPLETE = "PROJECT_INCOMPLETE";
    public static final String PROJECT_NOT_FUNDED = "PROJECT_NOT_FUNDED";
    public static final String INVALID_PROJECT_STATE = "INVALID_PROJECT_STATE";
    public static final String INVALID_APPLICATION_STATE = "INVALID_APPLICATION_STATE";
    public static final String PROJECT_FULL = "PROJECT_FULL";
    public static final String APPLICATION_EXISTS = "APPLICATION_EXISTS";
    public static final String MILESTONES_OPEN = "MILESTONES_OPEN";
    public static final String ORGANISATION_NOT_VETTED = "ORGANISATION_NOT_VETTED";

    private ProjectErrors() {
    }
}
