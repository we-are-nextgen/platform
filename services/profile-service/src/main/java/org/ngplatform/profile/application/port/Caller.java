package org.ngplatform.profile.application.port;

import org.ngplatform.profile.domain.Persona;

import java.util.Set;

/**
 * What the use cases need to know about the caller, taken from the token by the API layer.
 *
 * @param subject     the token subject (Keycloak user ID)
 * @param displayName the name claim, used on first sign-in
 * @param email       the email claim, used to accept invitations sent by email; never stored here
 * @param persona     the persona chosen at sign-up, if the token carries it
 * @param locale      the locale claim, if any
 * @param roles       realm roles
 */
public record Caller(String subject, String displayName, String email, Persona persona, String locale,
                     Set<String> roles) {

    public boolean hasRole(String role) {
        return roles.contains(role);
    }
}
