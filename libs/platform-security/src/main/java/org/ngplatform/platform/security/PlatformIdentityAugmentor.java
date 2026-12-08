package org.ngplatform.platform.security;

import io.quarkus.security.identity.AuthenticationRequestContext;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.identity.SecurityIdentityAugmentor;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Optional;

/**
 * Adds the person context to every authenticated identity (LLD 4). Runs once per request after token
 * validation; the provider call runs on a worker thread so it may block or call profile-service.
 * Service accounts (client credentials) get no person context.
 */
@ApplicationScoped
public class PlatformIdentityAugmentor implements SecurityIdentityAugmentor {

    private final PersonContextProvider provider;

    @Inject
    public PlatformIdentityAugmentor(PersonContextProvider provider) {
        this.provider = provider;
    }

    @Override
    public Uni<SecurityIdentity> augment(SecurityIdentity identity, AuthenticationRequestContext context) {
        if (identity.isAnonymous() || identity.getPrincipal() == null) {
            return Uni.createFrom().item(identity);
        }
        String subject = identity.getPrincipal().getName();
        return context.runBlocking(() -> {
            Optional<PersonContext> person = provider.findBySubject(subject);
            if (person.isEmpty()) {
                return identity;
            }
            return QuarkusSecurityIdentity.builder(identity)
                    .addAttribute(PersonContext.ATTRIBUTE, person.get())
                    .build();
        });
    }
}
