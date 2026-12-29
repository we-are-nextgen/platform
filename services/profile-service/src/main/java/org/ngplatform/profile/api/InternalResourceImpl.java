package org.ngplatform.profile.api;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.profile.api.generated.model.LinkedAccounts;
import org.ngplatform.profile.api.generated.model.PersonContext;
import org.ngplatform.profile.api.generated.resources.InternalResource;
import org.ngplatform.profile.application.LinkedAccountService;
import org.ngplatform.profile.application.PersonContextService;
import org.ngplatform.profile.domain.ProfileErrors;

import java.util.UUID;

/**
 * For the other services only: the person context for their identity augmentors (LLD 4), by person ID or by token
 * subject, and a person's linked repository accounts (LLD 23.3).
 */
@RolesAllowed(Roles.SERVICE)
public class InternalResourceImpl implements InternalResource {

    @Inject
    PersonContextService contexts;
    @Inject
    LinkedAccountService linkedAccounts;
    @Inject
    ApiMapper mapper;

    @Override
    public PersonContext getPersonContext(UUID personId) {
        return contexts.internalById(personId).map(mapper::personContext)
                .orElseThrow(() -> Errors.notFound(ProfileErrors.PROFILE_NOT_FOUND, "No person " + personId));
    }

    @Override
    public PersonContext getPersonContextBySubject(String subject) {
        return contexts.internalBySubject(subject).map(mapper::personContext)
                .orElseThrow(() -> Errors.notFound(ProfileErrors.PROFILE_NOT_FOUND, "No person for this subject"));
    }

    @Override
    public LinkedAccounts getLinkedAccounts(UUID personId) {
        return mapper.linkedAccounts(personId, linkedAccounts.forPerson(personId));
    }
}
