package org.ngplatform.platform.security;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * What every service knows about the caller beyond the token (LLD 4), as returned by
 * profile-service GET /internal/v1/people/{personId}/context.
 */
public record PersonContext(
        UUID personId,
        String keycloakSubject,
        String status,
        String locale,
        Set<String> grantedConsents,
        List<OrganisationAccess> organisations) {

    public static final String ATTRIBUTE = "platform.person-context";

    public PersonContext {
        grantedConsents = grantedConsents == null ? Set.of() : Set.copyOf(grantedConsents);
        organisations = organisations == null ? List.of() : List.copyOf(organisations);
    }

    public boolean active() {
        return "ACTIVE".equals(status);
    }

    public boolean hasConsent(String type) {
        return grantedConsents.contains(type);
    }

    public Optional<OrganisationAccess> organisation(UUID organisationId) {
        return organisations.stream().filter(o -> o.organisationId().equals(organisationId)).findFirst();
    }

    /** True when the caller has one of the roles in the organisation. */
    public boolean hasOrgRole(UUID organisationId, String... roles) {
        return organisation(organisationId).map(o -> Set.of(roles).contains(o.role())).orElse(false);
    }

    public record OrganisationAccess(UUID organisationId, String role, String level, boolean vetted) {
    }
}
