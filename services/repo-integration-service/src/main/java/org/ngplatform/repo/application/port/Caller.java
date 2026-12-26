package org.ngplatform.repo.application.port;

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

    /** The caller's person ID; FORBIDDEN without a known, active person. */
    public UUID personId() {
        PersonContext p = person.orElseThrow(() ->
                Errors.forbidden(SharedErrorCodes.FORBIDDEN, "No profile for this account"));
        if (!p.active()) {
            throw Errors.forbidden(SharedErrorCodes.FORBIDDEN, "The account is not active");
        }
        return p.personId();
    }

    /** FORBIDDEN unless the caller holds one of the roles in the organisation (x-protection org-role). */
    public void requireOrgRole(UUID organisationId, String... orgRoles) {
        personId();
        if (!person.map(p -> p.hasOrgRole(organisationId, orgRoles)).orElse(false)) {
            throw Errors.forbidden(SharedErrorCodes.FORBIDDEN, "This needs an organisation role: %s",
                    String.join(" or ", orgRoles));
        }
    }
}
