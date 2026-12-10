package org.ngplatform.profile.infrastructure.identity;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.platform.security.PersonContext;
import org.ngplatform.platform.security.PersonContextProvider;
import org.ngplatform.profile.application.PersonContextService;

import java.util.Optional;

/**
 * profile-service builds the person context from its own tables (LLD 4); the other services use the
 * generated profile-service client instead. Replaces the platform's default provider.
 */
@ApplicationScoped
public class LocalPersonContextProvider implements PersonContextProvider {

    private final PersonContextService contexts;

    @Inject
    public LocalPersonContextProvider(PersonContextService contexts) {
        this.contexts = contexts;
    }

    @Override
    public Optional<PersonContext> findBySubject(String keycloakSubject) {
        return contexts.bySubject(keycloakSubject);
    }
}
