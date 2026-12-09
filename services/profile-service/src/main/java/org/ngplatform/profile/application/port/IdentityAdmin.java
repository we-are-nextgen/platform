package org.ngplatform.profile.application.port;

/**
 * The Keycloak admin operations profile-service needs (LLD 23.1): write the user's locale, and disable
 * the user on erasure or a REMOVAL sanction. Called after the transaction commits.
 */
public interface IdentityAdmin {

    void setLocale(String keycloakSubject, String locale);

    void disableUser(String keycloakSubject);
}
