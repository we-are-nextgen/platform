package org.ngplatform.platform.security;

import java.util.Optional;

/**
 * Port that loads the person context for a token subject. profile-service implements it from its own
 * tables; every other service implements it with the generated profile-service client and a 60-second
 * cache (LLD 4, 13). Implementations may block: the augmentor calls them on a worker thread.
 */
public interface PersonContextProvider {

    /**
     * Build property choosing the provider: {@code remote} (profile-service over REST, every other service),
     * {@code test} (in-memory, from platform-test), or {@code none} (default).
     */
    String SOURCE = "platform.person-context.source";

    Optional<PersonContext> findBySubject(String keycloakSubject);
}
