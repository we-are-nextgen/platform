package org.ngplatform.repo.domain;

/** Service error codes from services/repo-integration-service/contracts/errors.yaml. */
public final class RepoErrors {

    public static final String INSTALLATION_NOT_FOUND = "INSTALLATION_NOT_FOUND";
    public static final String LINKED_REPOSITORY_NOT_FOUND = "LINKED_REPOSITORY_NOT_FOUND";
    public static final String INSTALLATION_NOT_CLAIMED = "INSTALLATION_NOT_CLAIMED";
    public static final String REPOSITORY_NOT_ACCESSIBLE = "REPOSITORY_NOT_ACCESSIBLE";
    public static final String REPOSITORY_ALREADY_LINKED = "REPOSITORY_ALREADY_LINKED";
    public static final String WEBHOOK_SIGNATURE_INVALID = "WEBHOOK_SIGNATURE_INVALID";
    public static final String PROVIDER_RATE_LIMITED = "PROVIDER_RATE_LIMITED";
    public static final String PROVIDER_UNAVAILABLE = "PROVIDER_UNAVAILABLE";

    private RepoErrors() {
    }
}
