package org.ngplatform.skill.api;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import org.ngplatform.skill.api.generated.model.PersonSkillList;
import org.ngplatform.skill.api.generated.model.SkillResolveRequest;
import org.ngplatform.skill.api.generated.model.SkillResolveResult;
import org.ngplatform.skill.api.generated.resources.InternalResource;
import org.ngplatform.skill.application.PersonSkillService;
import org.ngplatform.skill.application.TaxonomyService;

import java.util.UUID;

/** /internal/v1/**: x-protection service. */
public class InternalResourceImpl implements InternalResource {

    @Inject
    PersonSkillService skills;
    @Inject
    TaxonomyService taxonomy;
    @Inject
    ApiMapper mapper;

    @Override
    @RolesAllowed(Roles.SERVICE)
    public PersonSkillList getPersonSkillsInternal(UUID personId) {
        return mapper.personSkills(skills.all(personId));
    }

    @Override
    @RolesAllowed(Roles.SERVICE)
    public SkillResolveResult resolveSkills(SkillResolveRequest r) {
        return mapper.resolved(taxonomy.resolve(r.getTerms()));
    }
}
