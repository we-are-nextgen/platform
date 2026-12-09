package org.ngplatform.profile.api;

import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import org.ngplatform.profile.api.generated.model.PublicPerson;
import org.ngplatform.profile.api.generated.resources.PeopleResource;
import org.ngplatform.profile.application.MeService;

import java.util.UUID;

/** /api/v1/people/{personId} (x-protection: public). */
@PermitAll
public class PeopleResourceImpl implements PeopleResource {

    @Inject
    MeService me;
    @Inject
    ApiMapper mapper;

    @Override
    public PublicPerson getPerson(UUID personId, String acceptLanguage) {
        return mapper.publicPerson(me.publicProfile(personId));
    }
}
