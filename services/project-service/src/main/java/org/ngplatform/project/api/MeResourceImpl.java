package org.ngplatform.project.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import org.ngplatform.project.api.generated.model.ApplicationPage;
import org.ngplatform.project.api.generated.model.ApplicationStatus;
import org.ngplatform.project.api.generated.model.ProjectStatus;
import org.ngplatform.project.api.generated.model.ProjectSummaryPage;
import org.ngplatform.project.api.generated.resources.MeResource;
import org.ngplatform.project.application.ApplicationService;
import org.ngplatform.project.application.ProjectQueries;

/** /api/v1/me/** (x-protection: signed-in). */
@Authenticated
public class MeResourceImpl implements MeResource {

    @Inject
    ProjectQueries queries;
    @Inject
    ApplicationService applications;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;

    @Override
    public ProjectSummaryPage listMyProjects(ProjectStatus status, String cursor, Integer limit, String acceptLanguage) {
        return mapper.summaryPage(queries.listForMember(callers.required().personId(), mapper.projectStatus(status),
                cursor, limit));
    }

    @Override
    public ApplicationPage listMyApplications(ApplicationStatus status, String cursor, Integer limit,
                                              String acceptLanguage) {
        return mapper.applicationPage(applications.listMine(callers.required(), mapper.applicationStatus(status),
                cursor, limit));
    }
}
