package org.ngplatform.skill.api;

import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.skill.api.generated.model.SkillArea;
import org.ngplatform.skill.api.generated.model.SkillAreaCreate;
import org.ngplatform.skill.api.generated.model.SkillAreaPage;
import org.ngplatform.skill.api.generated.model.SkillAreaUpdate;
import org.ngplatform.skill.api.generated.resources.SkillAreasResource;
import org.ngplatform.skill.application.TaxonomyService;

import java.net.URI;
import java.util.UUID;

/** /api/v1/skill-areas/**: public reads, taxonomy-curator writes (decided on #39). */
public class SkillAreasResourceImpl implements SkillAreasResource {

    @Inject
    TaxonomyService taxonomy;
    @Inject
    ApiMapper mapper;
    @Inject
    ResponseMeta meta;

    @Override
    @RolesAllowed(Roles.TAXONOMY_CURATOR)
    public SkillArea createSkillArea(SkillAreaCreate c, String acceptLanguage) {
        var area = taxonomy.createArea(c.getCode(), c.getNames(), c.getTrackId());
        meta.created(URI.create("/api/v1/skill-areas/" + area.id())).etag(area.version());
        return mapper.area(area);
    }

    @Override
    @PermitAll
    public SkillArea getSkillArea(UUID areaId, String acceptLanguage) {
        var area = taxonomy.area(areaId);
        meta.etag(area.version());
        return mapper.area(area);
    }

    @Override
    @PermitAll
    public SkillAreaPage listSkillAreas(UUID trackId, String cursor, Integer limit, String acceptLanguage) {
        return mapper.areas(taxonomy.areas(trackId, cursor, limit));
    }

    @Override
    @RolesAllowed(Roles.TAXONOMY_CURATOR)
    public SkillArea updateSkillArea(UUID areaId, String ifMatch, SkillAreaUpdate u, String acceptLanguage) {
        var area = taxonomy.updateArea(areaId, ifMatch, Patch.orNull(u.getNames()), u.getTrackId());
        meta.etag(area.version());
        return mapper.area(area);
    }
}
