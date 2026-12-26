package org.ngplatform.repo.api;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.core.Response;
import org.ngplatform.repo.api.generated.model.AccountSignals;
import org.ngplatform.repo.api.generated.model.EvidenceFetchRequest;
import org.ngplatform.repo.api.generated.resources.InternalResource;

/** /internal/v1/**: x-protection service (with evidence fetching and account signals). */
public class InternalResourceImpl implements InternalResource {

    @Override
    @RolesAllowed(Roles.SERVICE)
    public Response fetchEvidence(EvidenceFetchRequest evidenceFetchRequest) {
        throw NotBuiltYet.operation("fetchEvidence");
    }

    @Override
    @RolesAllowed(Roles.SERVICE)
    public AccountSignals getAccountSignals(Long externalAccountId) {
        throw NotBuiltYet.operation("getAccountSignals");
    }
}
