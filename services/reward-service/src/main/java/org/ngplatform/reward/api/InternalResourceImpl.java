package org.ngplatform.reward.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.reward.api.generated.model.Allocation;
import org.ngplatform.reward.api.generated.model.AllocationRequest;
import org.ngplatform.reward.api.generated.resources.InternalResource;
import org.ngplatform.reward.application.FundingService;

import java.util.UUID;

/** /internal/v1/code-pools/{poolId}/allocations: service accounts only (bootcamp-service). */
public class InternalResourceImpl implements InternalResource {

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
    public Allocation allocateCodes(UUID poolId, UUID idempotencyKey, AllocationRequest b) {
        var a = funding.allocate(poolId, callers.required(), idempotencyKey, b.getPersonId(),
                b.getQuantity() == null ? 1 : b.getQuantity());
        meta.status(201);
        return mapper.allocation(a);
    }
}
