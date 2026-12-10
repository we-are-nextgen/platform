package org.ngplatform.platform.security;

import java.util.Optional;

/**
 * Port that loads the person context for a token subject. profile-service implements it from its own
 * tables; every other service implements it with the generated profile-service client and a 60-second
 * cache (LLD 4, 13). Implementations may block: the augmentor calls them on a worker thread.
 */
public interface PersonContextProvider {

    Optional<PersonContext> findBySubject(String keycloakSubject);
}
