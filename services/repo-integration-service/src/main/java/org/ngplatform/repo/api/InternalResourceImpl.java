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
     * RepositoryEvidenceFetched events. The request does not name the project: the project of the contribution's
     * earlier events is used when there was one.
     */
    @Override
    @RolesAllowed(Roles.SERVICE)
    public Response fetchEvidence(EvidenceFetchRequest request) {
        evidence.request(request.getContributionId(), null, request.getItems().stream()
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
