package org.ngplatform.platform.security;

import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;

/** Used until a service supplies its own provider; callers then have a token but no person context. */
@DefaultBean
@ApplicationScoped
public class NoPersonContextProvider implements PersonContextProvider {

    @Override
    public Optional<PersonContext> findBySubject(String keycloakSubject) {
        return Optional.empty();
    }
}
