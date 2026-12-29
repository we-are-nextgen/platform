package org.ngplatform.trustsafety.application.port;

import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.SharedErrorCodes;
import org.ngplatform.platform.security.PersonContext;
import org.ngplatform.platform.security.PersonContext.OrganisationAccess;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The caller as the use cases see it: token subject, realm roles and the person context from profile-service
 * (LLD 4), which carries the caller's organisation roles and whether each organisation is vetted.
 */
public record Caller(String subject, Set<String> roles, Optional<PersonContext> person) {

    public static final String SERVICE_ROLE = "service";
    public static final String MODERATOR = "moderator";

    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    /** The caller's person ID; FORBIDDEN without a known, active person. */
    public UUID personId() {
        PersonContext p = person.orElseThrow(() ->
                Errors.forbidden(SharedErrorCodes.FORBIDDEN, "No profile for this account"));
        if (!p.active()) {
            throw Errors.forbidden(SharedErrorCodes.FORBIDDEN, "The account is not active");
        }
        return p.personId();
    }

    public Optional<OrganisationAccess> organisation(UUID organisationId) {
        return person.flatMap(p -> p.organisation(organisationId));
    }

    public boolean hasOrgRole(UUID organisationId, String... roles) {
        return person.map(p -> p.hasOrgRole(organisationId, roles)).orElse(false);
    }

    /** x-protection org-role; FORBIDDEN otherwise. */
    public void requireOrgRole(UUID organisationId, String... roles) {
        personId();
        if (!hasOrgRole(organisationId, roles)) {
            throw Errors.forbidden(SharedErrorCodes.FORBIDDEN, "Organisation role required");
        }
    }

    /** The organisations in which the caller holds one of the roles. */
    public Set<UUID> organisationsWith(String... roles) {
        Set<String> wanted = Set.of(roles);
        return person.map(p -> p.organisations().stream().filter(o -> wanted.contains(o.role()))
                .map(OrganisationAccess::organisationId).collect(Collectors.toSet())).orElse(Set.of());
    }

    public void requireService() {
        if (!hasRole(SERVICE_ROLE)) {
            throw Errors.forbidden(SharedErrorCodes.FORBIDDEN, "Service role required");
        }
    }
}
