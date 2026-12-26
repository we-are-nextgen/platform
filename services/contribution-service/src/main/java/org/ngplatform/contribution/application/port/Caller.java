package org.ngplatform.contribution.application.port;

import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.SharedErrorCodes;
import org.ngplatform.platform.security.PersonContext;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The caller as the use cases see it: token subject, realm roles and the person context from profile-service
 * (LLD 4). The context is empty for service accounts and for people profile-service does not know.
 */
public record Caller(String subject, Set<String> roles, Optional<PersonContext> person) {

    public static final String MODERATOR = "moderator";
    public static final String PLATFORM_ADMIN = "platform-admin";

    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    public boolean isStaff() {
        return hasRole(MODERATOR) || hasRole(PLATFORM_ADMIN);
    }

    /** The caller's person ID, or null. */
    public UUID personIdOrNull() {
        return person.map(PersonContext::personId).orElse(null);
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

    /** True when the caller holds one of the roles in the organisation. */
    public boolean hasOrgRole(UUID organisationId, String... orgRoles) {
        return person.map(p -> p.hasOrgRole(organisationId, orgRoles)).orElse(false);
    }

    /** A recruiter of a vetted organisation (organisation role RECRUITER, LLD 15). */
    public boolean isRecruiter() {
        return person.map(p -> p.organisations().stream()
                .anyMatch(o -> "RECRUITER".equals(o.role()) && o.vetted())).orElse(false);
    }

    /** Vetted status of the organisation as the person context reports it, if the caller belongs to it. */
    public Optional<Boolean> organisationVetted(UUID organisationId) {
        return person.flatMap(p -> p.organisation(organisationId)).map(PersonContext.OrganisationAccess::vetted);
    }
}
