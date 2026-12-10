package org.ngplatform.platform.security;

import io.quarkus.security.identity.SecurityIdentity;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.PlatformException;
import org.ngplatform.platform.errors.SharedErrorCodes;

import java.util.Optional;
import java.util.UUID;

/**
 * The caller of the current request, as use cases see it (LLD 4, 17). Use cases ask this bean, never the
 * token directly. The require* methods throw the shared FORBIDDEN or UNAUTHENTICATED codes.
 */
@RequestScoped
public class CurrentCaller {

    public static final String SERVICE_ROLE = "service";

    private final SecurityIdentity identity;

    @Inject
    public CurrentCaller(SecurityIdentity identity) {
        this.identity = identity;
    }

    public boolean isAnonymous() {
        return identity.isAnonymous();
    }

    public String subject() {
        return identity.getPrincipal().getName();
    }

    public Optional<PersonContext> person() {
        return Optional.ofNullable(identity.<PersonContext>getAttribute(PersonContext.ATTRIBUTE));
    }

    /** The caller's person ID; UNAUTHENTICATED when the caller is not a known person. */
    public UUID personId() {
        return person().map(PersonContext::personId).orElseThrow(() ->
                new PlatformException(SharedErrorCodes.UNAUTHENTICATED, 401, "No person for this token"));
    }

    public boolean hasRole(String realmRole) {
        return identity.hasRole(realmRole);
    }

    public boolean isService() {
        return hasRole(SERVICE_ROLE);
    }

    /** A string claim from the access token, for example "email" or "locale". */
    public Optional<String> claim(String name) {
        if (identity.getPrincipal() instanceof JsonWebToken jwt) {
            Object value = jwt.getClaim(name);
            return Optional.ofNullable(value).map(Object::toString).filter(v -> !v.isBlank());
        }
        return Optional.empty();
    }

    public java.util.Set<String> roles() {
        return identity.getRoles();
    }

    /** The token's authentication level (acr), if the token is a JWT that carries one. */
    public Optional<String> authLevel() {
        if (identity.getPrincipal() instanceof JsonWebToken jwt) {
            Object acr = jwt.getClaim("acr");
            return Optional.ofNullable(acr).map(Object::toString);
        }
        return Optional.empty();
    }

    public CurrentCaller requireAuthenticated() {
        if (isAnonymous()) {
            throw new PlatformException(SharedErrorCodes.UNAUTHENTICATED, 401, null);
        }
        return this;
    }

    /** Staff check, for example requireRole("moderator"). */
    public CurrentCaller requireRole(String realmRole) {
        requireAuthenticated();
        if (!hasRole(realmRole)) {
            throw Errors.forbidden(SharedErrorCodes.FORBIDDEN, "Role " + realmRole + " is required");
        }
        return this;
    }

    /** Organisation role check (x-protection level org-role). */
    public CurrentCaller requireOrgRole(UUID organisationId, String... roles) {
        requireAuthenticated();
        boolean allowed = person().map(p -> p.hasOrgRole(organisationId, roles)).orElse(false);
        if (!allowed) {
            throw Errors.forbidden(SharedErrorCodes.FORBIDDEN, "Organisation role required");
        }
        return this;
    }

    /** Step-up check (x-protection stepUp: true). */
    public CurrentCaller requireAuthLevel(String level) {
        requireAuthenticated();
        if (!AuthLevels.satisfies(authLevel().orElse(null), level)) {
            throw Errors.stepUpRequired(level);
        }
        return this;
    }

    /** Ownership check: the record belongs to the caller. */
    public CurrentCaller requireSelf(UUID ownerPersonId) {
        if (!personId().equals(ownerPersonId)) {
            throw Errors.forbidden(SharedErrorCodes.FORBIDDEN, "Not your record");
        }
        return this;
    }
}
