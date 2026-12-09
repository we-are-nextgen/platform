package org.ngplatform.profile.api;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.profile.api.generated.model.PersonContext;
import org.ngplatform.profile.api.generated.resources.InternalResource;
import org.ngplatform.profile.application.PersonContextService;
import org.ngplatform.profile.domain.ProfileErrors;

import java.util.UUID;

/** GET /internal/v1/people/{personId}/context for the other services' identity augmentors (LLD 4). */
@RolesAllowed(Roles.SERVICE)
public class InternalResourceImpl implements InternalResource {

    @Inject
    PersonContextService contexts;
    @Inject
    ApiMapper mapper;

    @Override
    public PersonContext getPersonContext(UUID personId) {
        return contexts.byId(personId).map(mapper::personContext)
                .orElseThrow(() -> Errors.notFound(ProfileErrors.PROFILE_NOT_FOUND, "No person " + personId));
    }
}
