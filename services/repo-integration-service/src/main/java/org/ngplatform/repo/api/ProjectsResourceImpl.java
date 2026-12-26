package org.ngplatform.repo.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.repo.api.generated.model.LinkedRepository;
import org.ngplatform.repo.api.generated.model.LinkedRepositoryPage;
import org.ngplatform.repo.api.generated.model.RepositoryLink;
import org.ngplatform.repo.api.generated.resources.ProjectsResource;
import org.ngplatform.repo.application.LinkingService;

import java.util.UUID;

/** /projects/{projectId}/repositories: x-protection project-role, checked by the use cases. */
public class ProjectsResourceImpl implements ProjectsResource {

    @Inject
    LinkingService linking;

    @Inject
    Callers callers;

    @Inject
    ResponseMeta meta;

    @Override
    @Authenticated
    public LinkedRepository linkRepository(UUID projectId, RepositoryLink link, String acceptLanguage) {
        // no single-repository read operation exists, so 201 comes without a Location
        meta.status(201);
        return toApi(linking.link(callers.required(), projectId, link.getInstallationId(), link.getExternalRepoId(),
                Boolean.TRUE.equals(link.getPublicEvidence())));
    }

    @Override
    @Authenticated
    public LinkedRepositoryPage listProjectRepositories(UUID projectId, String cursor, Integer limit,
                                                        String acceptLanguage) {
        var page = linking.list(callers.required(), projectId, cursor, limit);
        var out = new LinkedRepositoryPage();
        out.setItems(page.items().stream().map(ProjectsResourceImpl::toApi).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }

    @Override
    @Authenticated
    public Response unlinkRepository(UUID projectId, UUID repositoryId, String acceptLanguage) {
        linking.unlink(callers.required(), projectId, repositoryId);
        return Response.noContent().build();
    }

    static LinkedRepository toApi(org.ngplatform.repo.domain.LinkedRepository r) {
        var out = new LinkedRepository();
        out.setId(r.id());
        out.setInstallationId(r.installationId());
        out.setProjectId(r.projectId());
        out.setExternalRepoId(r.externalRepoId());
        out.setFullName(r.fullName());
        out.setDefaultBranch(r.defaultBranch());
        out.setPrivate(r.privateRepository());
        out.setPublicEvidence(r.publicEvidence());
        out.setStatus(LinkedRepository.StatusEnum.fromString(r.status().name()));
        return out;
    }
}
