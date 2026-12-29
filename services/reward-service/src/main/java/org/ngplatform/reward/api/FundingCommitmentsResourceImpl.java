package org.ngplatform.reward.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import org.ngplatform.platform.security.RequiresAuthLevel;
import org.ngplatform.reward.api.generated.model.FundingCommitment;
import org.ngplatform.reward.api.generated.resources.FundingCommitmentsResource;
import org.ngplatform.reward.application.FundingService;

import java.util.UUID;

/** /api/v1/funding-commitments/{id}/**: org role OWNER of the funder. */
public class FundingCommitmentsResourceImpl implements FundingCommitmentsResource {

    @Inject
    FundingService funding;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;

    @Override
    @Authenticated
    @RequiresAuthLevel
    public FundingCommitment acceptObligation(UUID commitmentId, String acceptLanguage) {
        return mapper.commitment(funding.acceptObligation(commitmentId, callers.required()));
    }

    @Override
    @Authenticated
    public FundingCommitment withdrawCommitment(UUID commitmentId, String acceptLanguage) {
        return mapper.commitment(funding.withdraw(commitmentId, callers.required()));
    }
}
