package org.ngplatform.platform.security;

import io.quarkus.arc.DefaultBean;
import io.quarkus.arc.properties.IfBuildProperty;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;

/**
 * Used when platform.person-context.source is none or not set, and no service bean replaces it (profile-service
 * has its own). Callers then have a token but no person context.
 */
@DefaultBean
@IfBuildProperty(name = PersonContextProvider.SOURCE, stringValue = "none", enableIfMissing = true)
@ApplicationScoped
public class NoPersonContextProvider implements PersonContextProvider {

    @Override
    public Optional<PersonContext> findBySubject(String keycloakSubject) {
        return Optional.empty();
    }
}
