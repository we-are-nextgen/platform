package org.ngplatform.profile.domain;

/** Service error codes from services/profile-service/contracts/errors.yaml. */
public final class ProfileErrors {

    public static final String PROFILE_NOT_FOUND = "PROFILE_NOT_FOUND";
    public static final String ORGANISATION_NOT_FOUND = "ORGANISATION_NOT_FOUND";
    public static final String MEMBERSHIP_NOT_FOUND = "MEMBERSHIP_NOT_FOUND";
    public static final String INVITATION_NOT_FOUND = "INVITATION_NOT_FOUND";
    public static final String CONTACT_REQUEST_NOT_FOUND = "CONTACT_REQUEST_NOT_FOUND";
    public static final String BLOCK_NOT_FOUND = "BLOCK_NOT_FOUND";
    public static final String ORGANISATION_NOT_VETTED = "ORGANISATION_NOT_VETTED";
    public static final String LAST_OWNER = "LAST_OWNER";
    public static final String MEMBERSHIP_EXISTS = "MEMBERSHIP_EXISTS";
    public static final String INVALID_CONTACT_REQUEST_STATE = "INVALID_CONTACT_REQUEST_STATE";
    public static final String CONTACT_NOT_ALLOWED = "CONTACT_NOT_ALLOWED";
    public static final String BLOCKED = "BLOCKED";
    public static final String CONTACT_ALREADY_PENDING = "CONTACT_ALREADY_PENDING";
    public static final String CONTACT_COOLDOWN = "CONTACT_COOLDOWN";
    public static final String CONTACT_WEEKLY_LIMIT = "CONTACT_WEEKLY_LIMIT";

    private ProfileErrors() {
    }
}
