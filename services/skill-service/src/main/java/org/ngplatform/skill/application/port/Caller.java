package org.ngplatform.skill.application.port;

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
}
