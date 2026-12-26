package org.ngplatform.contribution.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import org.ngplatform.contribution.api.generated.model.ContributionPage;
import org.ngplatform.contribution.api.generated.model.ContributionStatus;
import org.ngplatform.contribution.api.generated.resources.ProjectsResource;
import org.ngplatform.contribution.application.ContributionQueries;

import java.util.UUID;

/** /api/v1/projects/{projectId}/contributions: x-protection project-role (checked in the use case). */
public class ProjectsResourceImpl implements ProjectsResource {

    @Inject
    ContributionQueries queries;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;

    @Override
    @Authenticated
    public ContributionPage listProjectContributions(UUID projectId, ContributionStatus status, String cursor,
                                                     Integer limit, String acceptLanguage) {
        return mapper.page(queries.forProject(projectId, callers.required(), mapper.status(status), cursor, limit));
    }
}
