package org.ngplatform.repo.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import org.ngplatform.repo.api.generated.model.Installation;
import org.ngplatform.repo.api.generated.model.InstallationPage;
import org.ngplatform.repo.api.generated.resources.OrganisationsResource;
import org.ngplatform.repo.application.InstallationService;

import java.util.UUID;

/** /organisations/{orgId}/installations: x-protection org-role OWNER, checked by the use cases. */
public class OrganisationsResourceImpl implements OrganisationsResource {

    @Inject
    InstallationService installations;

    @Inject
    Callers callers;

    @Override
    @Authenticated
    public InstallationPage listInstallations(UUID orgId, Boolean unclaimed, String cursor, Integer limit,
                                              String acceptLanguage) {
        var page = installations.list(callers.required(), orgId, Boolean.TRUE.equals(unclaimed), cursor, limit);
        var out = new InstallationPage();
        out.setItems(page.items().stream().map(OrganisationsResourceImpl::toApi).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }

    @Override
    @Authenticated
    public Installation claimInstallation(UUID orgId, UUID installationId, String acceptLanguage) {
        return toApi(installations.claim(callers.required(), orgId, installationId));
    }

    static Installation toApi(org.ngplatform.repo.domain.Installation i) {
        var out = new Installation();
        out.setId(i.id());
        out.setProvider(Installation.ProviderEnum.fromString(org.ngplatform.repo.domain.Installation.PROVIDER));
        out.setExternalInstallationId(i.externalInstallationId());
        out.setAccountLogin(i.accountLogin());
        out.setAccountType(Installation.AccountTypeEnum.fromString(i.accountType()));
        out.setOrganisationId(i.organisationId());
        out.setStatus(Installation.StatusEnum.fromString(i.status().name()));
        return out;
    }
}
