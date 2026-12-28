package org.ngplatform.repo.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import org.ngplatform.repo.api.generated.model.AvailableRepository;
import org.ngplatform.repo.api.generated.model.AvailableRepositoryPage;
import org.ngplatform.repo.api.generated.resources.InstallationsResource;
import org.ngplatform.repo.application.LinkingService;

import java.util.UUID;

/** /installations/{installationId}/repositories: x-protection org-role OWNER or MEMBER, checked by the use case. */
public class InstallationsResourceImpl implements InstallationsResource {

    @Inject
    LinkingService linking;

    @Inject
    Callers callers;

    @Override
    @Authenticated
    public AvailableRepositoryPage listInstallationRepositories(UUID installationId, String cursor, Integer limit,
                                                                String acceptLanguage) {
        var page = linking.available(callers.required(), installationId, cursor, limit);
        var out = new AvailableRepositoryPage();
        out.setItems(page.items().stream().map(a -> {
            var r = new AvailableRepository();
            r.setExternalRepoId(a.repository().externalRepoId());
            r.setFullName(a.repository().fullName());
            r.setPrivate(a.repository().privateRepository());
            r.setDefaultBranch(a.repository().defaultBranch());
            r.setLinkedProjectId(a.linkedProjectId());
            return r;
        }).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }
}
