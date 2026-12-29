package org.ngplatform.repo.api;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import org.ngplatform.repo.application.AccountSignalsService;
import org.ngplatform.repo.application.EvidenceFetching;
import org.ngplatform.repo.domain.EvidenceKind;
import org.ngplatform.repo.api.generated.model.AccountSignals;
import org.ngplatform.repo.api.generated.model.EvidenceFetchRequest;
import org.ngplatform.repo.api.generated.resources.InternalResource;

/** /internal/v1/**: x-protection service. */
public class InternalResourceImpl implements InternalResource {

    private final EvidenceFetching evidence;
    private final AccountSignalsService signals;

    @Inject
    public InternalResourceImpl(EvidenceFetching evidence, AccountSignalsService signals) {
        this.evidence = evidence;
        this.signals = signals;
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

    /** For trust-safety-service's identity check; public GitHub data only. */
    @Override
    @RolesAllowed(Roles.SERVICE)
    public AccountSignals getAccountSignals(Long externalAccountId) {
        org.ngplatform.repo.domain.AccountSignals s = signals.signals(externalAccountId);
        AccountSignals out = new AccountSignals();
        out.setExternalAccountId(s.externalAccountId());
        out.setLogin(s.login());
        out.setAccountCreatedAt(s.accountCreatedAt());
        out.setSuspended(s.suspended());
        out.setPublicRepos(s.publicRepos());
        out.setFetchedAt(s.fetchedAt());
        return out;
    }
}
