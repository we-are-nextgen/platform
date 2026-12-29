package org.ngplatform.reward.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.reward.api.generated.model.CommitmentCreate;
import org.ngplatform.reward.api.generated.model.FundingCommitment;
import org.ngplatform.reward.api.generated.model.FundingCommitmentPage;
import org.ngplatform.reward.api.generated.resources.ProjectsResource;
import org.ngplatform.reward.application.FundingService;
import org.ngplatform.reward.domain.FundingMethod;

import java.util.UUID;

/** /api/v1/projects/{projectId}/funding-commitments: org role OWNER of the funder; project owner or funder members. */
public class ProjectsResourceImpl implements ProjectsResource {

    @Inject
    FundingService funding;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;
    @Inject
    ResponseMeta meta;

    @Override
    @Authenticated
    public FundingCommitment createFundingCommitment(UUID projectId, UUID idempotencyKey, CommitmentCreate b,
                                                     String acceptLanguage) {
        var c = funding.create(projectId, callers.required(), idempotencyKey, b.getRewardOfferId(),
                b.getFunderOrganisationId(), FundingMethod.valueOf(b.getMethod().value()), b.getQuantity());
        meta.status(201).etag(c.version());
        return mapper.commitment(c);
    }

    @Override
    @Authenticated
    public FundingCommitmentPage listFundingCommitments(UUID projectId, String cursor, Integer limit,
                                                        String acceptLanguage) {
        return mapper.commitments(funding.list(projectId, callers.required(), cursor, limit));
    }
}
