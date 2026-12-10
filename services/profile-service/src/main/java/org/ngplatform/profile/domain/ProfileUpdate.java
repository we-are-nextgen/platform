package org.ngplatform.profile.domain;

import java.util.List;
import java.util.UUID;

/** Changes to a profile; a null field is left unchanged. */
public record ProfileUpdate(
        String displayName,
        String headline,
        String bio,
        String country,
        String city,
        String photoUrl,
        String locale,
        String timeZone,
        Persona persona,
        UUID domainId,
        List<UUID> jobRoleIds,
        Boolean adultDeclared,
        String termsVersion) {
}
