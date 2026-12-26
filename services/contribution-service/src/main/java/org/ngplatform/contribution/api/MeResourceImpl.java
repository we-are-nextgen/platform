package org.ngplatform.contribution.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import org.ngplatform.contribution.api.generated.model.AttestationQueueItemPage;
import org.ngplatform.contribution.api.generated.model.ContributionPage;
import org.ngplatform.contribution.api.generated.model.ContributionStatus;
import org.ngplatform.contribution.api.generated.resources.MeResource;
import org.ngplatform.contribution.application.ContributionQueries;

import java.util.UUID;

/** /api/v1/me/**: the caller's own contributions and attestation queue. */
public class MeResourceImpl implements MeResource {

    @Inject
    ContributionQueries queries;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;

    @Override
    @Authenticated
    public ContributionPage listMyContributions(ContributionStatus status, UUID projectId, String cursor,
                                                Integer limit, String acceptLanguage) {
        return mapper.page(queries.mine(callers.required(), mapper.status(status), projectId, cursor, limit));
    }

    /** x-protection: signed-in; the queue holds records of projects the caller owns or maintains. */
    @Override
    @Authenticated
    public AttestationQueueItemPage getAttestationQueue(String cursor, Integer limit, String acceptLanguage) {
        return mapper.queue(queries.attestationQueue(callers.required(), cursor, limit));
    }
}
