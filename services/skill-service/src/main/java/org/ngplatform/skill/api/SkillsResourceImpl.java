package org.ngplatform.skill.api;

import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.skill.api.generated.model.Skill;
import org.ngplatform.skill.api.generated.model.SkillCreate;
import org.ngplatform.skill.api.generated.model.SkillPage;
import org.ngplatform.skill.api.generated.model.SkillType;
import org.ngplatform.skill.api.generated.model.SkillUpdate;
import org.ngplatform.skill.api.generated.resources.SkillsResource;
import org.ngplatform.skill.application.TaxonomyService;

import java.net.URI;
import java.util.UUID;

/** /api/v1/skills/**: public reads, taxonomy-curator writes (LLD 23.4). */
public class SkillsResourceImpl implements SkillsResource {

    @Inject
    TaxonomyService taxonomy;
    @Inject
    ApiMapper mapper;
    @Inject
    ResponseMeta meta;

    @Override
    @RolesAllowed(Roles.TAXONOMY_CURATOR)
    public Skill createSkill(SkillCreate c, String acceptLanguage) {
        var skill = taxonomy.createSkill(c.getCode(), c.getAreaId(), mapper.type(c.getType()), c.getNames(),
                ApiMapper.uri(c.getEscoUri()), c.getSfiaCode(), c.getAliases());
        meta.created(URI.create("/api/v1/skills/" + skill.id())).etag(skill.version());
        return mapper.skill(skill);
    }

    @Override
    @PermitAll
    public Skill getSkill(UUID skillId, String acceptLanguage) {
        var skill = taxonomy.skill(skillId);
        meta.etag(skill.version());
        return mapper.skill(skill);
    }

    @Override
    @RolesAllowed(Roles.TAXONOMY_CURATOR)
    public Skill retireSkill(UUID skillId, String acceptLanguage) {
        var skill = taxonomy.retireSkill(skillId);
        meta.etag(skill.version());
        return mapper.skill(skill);
    }

    @Override
    @PermitAll
    public SkillPage searchSkills(String q, UUID areaId, UUID trackId, SkillType type, Boolean includeRetired,
                                  String cursor, Integer limit, String acceptLanguage) {
        return mapper.skills(taxonomy.search(q, areaId, trackId, mapper.type(type), includeRetired, cursor, limit));
    }

    @Override
    @RolesAllowed(Roles.TAXONOMY_CURATOR)
    public Skill updateSkill(UUID skillId, String ifMatch, SkillUpdate u, String acceptLanguage) {
        var skill = taxonomy.updateSkill(skillId, ifMatch, u.getAreaId(), Patch.orNull(u.getNames()),
                ApiMapper.uri(u.getEscoUri()), u.getSfiaCode(), Patch.orNull(u.getAliases()));
        meta.etag(skill.version());
        return mapper.skill(skill);
    }
}
