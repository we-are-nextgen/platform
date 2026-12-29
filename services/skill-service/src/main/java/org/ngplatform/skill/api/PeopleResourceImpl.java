package org.ngplatform.skill.api;

import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import org.ngplatform.skill.api.generated.model.PersonSkillList;
import org.ngplatform.skill.api.generated.resources.PeopleResource;
import org.ngplatform.skill.application.PersonSkillService;

import java.util.UUID;

/** /api/v1/people/{personId}/skills: public, Demonstrated and above when PUBLIC_PROFILE is granted. */
public class PeopleResourceImpl implements PeopleResource {

    @Inject
    PersonSkillService skills;
    @Inject
    ApiMapper mapper;

    @Override
    @PermitAll
    public PersonSkillList listPersonSkills(UUID personId, String acceptLanguage) {
        return mapper.personSkills(skills.publicView(personId));
    }
}
