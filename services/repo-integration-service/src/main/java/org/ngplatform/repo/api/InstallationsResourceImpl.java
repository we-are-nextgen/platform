package org.ngplatform.repo.api;

import io.quarkus.security.Authenticated;
import org.ngplatform.repo.api.generated.model.AvailableRepositoryPage;
import org.ngplatform.repo.api.generated.resources.InstallationsResource;

import java.util.UUID;

/** /installations/{installationId}/repositories: x-protection org-role OWNER or MEMBER (with linking). */
public class InstallationsResourceImpl implements InstallationsResource {

    @Override
    @Authenticated
    public AvailableRepositoryPage listInstallationRepositories(UUID installationId, String cursor, Integer limit,
                                                                String acceptLanguage) {
        throw NotBuiltYet.operation("listInstallationRepositories");
    }
}
