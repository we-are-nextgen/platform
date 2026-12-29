package org.ngplatform.skill.api;

import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.skill.api.generated.model.JobRole;
import org.ngplatform.skill.api.generated.model.JobRoleCreate;
import org.ngplatform.skill.api.generated.model.JobRolePage;
import org.ngplatform.skill.api.generated.model.JobRoleUpdate;
import org.ngplatform.skill.api.generated.resources.JobRolesResource;
import org.ngplatform.skill.application.TaxonomyService;

import java.net.URI;
import java.util.UUID;

/** /api/v1/job-roles/**: public reads, taxonomy-curator writes (decided on #39). */
public class JobRolesResourceImpl implements JobRolesResource {

    @Inject
    TaxonomyService taxonomy;
    @Inject
    ApiMapper mapper;
    @Inject
    ResponseMeta meta;

    @Override
    @RolesAllowed(Roles.TAXONOMY_CURATOR)
    public JobRole createJobRole(JobRoleCreate c, String acceptLanguage) {
        var role = taxonomy.createJobRole(c.getCode(), c.getNames(), c.getTrackId(), c.getSkillIds());
        meta.created(URI.create("/api/v1/job-roles/" + role.id())).etag(role.version());
        return mapper.jobRole(role);
    }

    @Override
    @PermitAll
    public JobRole getJobRole(UUID jobRoleId, String acceptLanguage) {
        var role = taxonomy.jobRole(jobRoleId);
        meta.etag(role.version());
        return mapper.jobRole(role);
    }

    @Override
    @PermitAll
    public JobRolePage listJobRoles(UUID trackId, String cursor, Integer limit, String acceptLanguage) {
        return mapper.jobRoles(taxonomy.jobRoles(trackId, cursor, limit));
    }

    @Override
    @RolesAllowed(Roles.TAXONOMY_CURATOR)
    public JobRole updateJobRole(UUID jobRoleId, String ifMatch, JobRoleUpdate u, String acceptLanguage) {
        var role = taxonomy.updateJobRole(jobRoleId, ifMatch, Patch.orNull(u.getNames()), u.getTrackId(),
                Patch.orNull(u.getSkillIds()));
        meta.etag(role.version());
        return mapper.jobRole(role);
    }
}
