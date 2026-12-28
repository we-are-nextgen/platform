package org.ngplatform.repo.api;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import org.ngplatform.repo.application.EvidenceFetching;
import org.ngplatform.repo.domain.EvidenceKind;
import org.ngplatform.repo.api.generated.model.AccountSignals;
import org.ngplatform.repo.api.generated.model.EvidenceFetchRequest;
import org.ngplatform.repo.api.generated.resources.InternalResource;

/** /internal/v1/**: x-protection service. Account signals come in a later step. */
public class InternalResourceImpl implements InternalResource {

    private final EvidenceFetching evidence;

    @Inject
    public InternalResourceImpl(EvidenceFetching evidence) {
        this.evidence = evidence;
    }

    /**
     * Fetches again what contribution-service asks for. The answer is 202 at once; the facts follow as
     * RepositoryEvidenceFetched events. Evidence counts only from repositories linked to the named project; a
     * request without one uses the project of the contribution's earlier events.
     */
    @Override
    @RolesAllowed(Roles.SERVICE)
    public Response fetchEvidence(EvidenceFetchRequest request) {
        evidence.request(request.getContributionId(), request.getProjectId(), request.getItems().stream()
                .map(i -> new EvidenceFetching.Requested(i.getEvidenceId(), EvidenceKind.valueOf(i.getKind().value()),
                        i.getExternalRef(), i.getRepositoryId()))
                .toList());
        return Response.accepted().build();
    }

    @Override
    @RolesAllowed(Roles.SERVICE)
    public AccountSignals getAccountSignals(Long externalAccountId) {
        throw NotBuiltYet.operation("getAccountSignals");
    }
}
