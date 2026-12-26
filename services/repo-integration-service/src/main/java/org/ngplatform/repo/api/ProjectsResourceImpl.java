package org.ngplatform.repo.api;

import io.quarkus.security.Authenticated;
import jakarta.ws.rs.core.Response;
import org.ngplatform.repo.api.generated.model.LinkedRepository;
import org.ngplatform.repo.api.generated.model.LinkedRepositoryPage;
import org.ngplatform.repo.api.generated.model.RepositoryLink;
import org.ngplatform.repo.api.generated.resources.ProjectsResource;

import java.util.UUID;

/** /projects/{projectId}/repositories: x-protection project-role (with linking). */
public class ProjectsResourceImpl implements ProjectsResource {

    @Override
    @Authenticated
    public LinkedRepository linkRepository(UUID projectId, RepositoryLink repositoryLink, String acceptLanguage) {
        throw NotBuiltYet.operation("linkRepository");
    }

    @Override
    @Authenticated
    public LinkedRepositoryPage listProjectRepositories(UUID projectId, String cursor, Integer limit,
                                                        String acceptLanguage) {
        throw NotBuiltYet.operation("listProjectRepositories");
    }

    @Override
    @Authenticated
    public Response unlinkRepository(UUID projectId, UUID repositoryId, String acceptLanguage) {
        throw NotBuiltYet.operation("unlinkRepository");
    }
}
