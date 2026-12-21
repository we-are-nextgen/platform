package org.ngplatform.profile.application.port;

import org.ngplatform.profile.domain.LinkedAccount;

import java.util.List;

/** Reads the repository accounts a person linked at sign-in; Keycloak holds them (LLD 1, 23.3). */
public interface LinkedAccountDirectory {

    /**
     * The linked accounts, empty when there are none. Throws DEPENDENCY_UNAVAILABLE when they cannot be read:
     * an empty answer would make callers treat an outage as a missing account.
     */
    List<LinkedAccount> forSubject(String keycloakSubject);
}
