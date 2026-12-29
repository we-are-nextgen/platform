package org.ngplatform.skill.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import org.ngplatform.skill.api.generated.model.DeclaredSkillsUpdate;
import org.ngplatform.skill.api.generated.model.PersonSkillList;
import org.ngplatform.skill.api.generated.resources.MeResource;
import org.ngplatform.skill.application.PersonSkillService;

/** /api/v1/me/skills/**: signed in. */
public class MeResourceImpl implements MeResource {

    @Inject
    PersonSkillService skills;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;

    @Override
    @Authenticated
    public PersonSkillList listMySkills(String acceptLanguage) {
        return mapper.personSkills(skills.mine(callers.required()));
    }

    @Override
    @Authenticated
    public PersonSkillList setDeclaredSkills(DeclaredSkillsUpdate u, String acceptLanguage) {
        return mapper.personSkills(skills.setDeclared(callers.required(), u.getSkillIds()));
    }
}
