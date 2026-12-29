package org.ngplatform.trustsafety.api;

import io.quarkus.security.Authenticated;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.platform.security.RequiresAuthLevel;
import org.ngplatform.trustsafety.api.generated.model.Appeal;
import org.ngplatform.trustsafety.api.generated.model.AppealCreate;
import org.ngplatform.trustsafety.api.generated.model.Sanction;
import org.ngplatform.trustsafety.api.generated.model.SanctionLift;
import org.ngplatform.trustsafety.api.generated.resources.SanctionsResource;
import org.ngplatform.trustsafety.application.SanctionService;

import java.util.UUID;

/** /api/v1/sanctions/{sanctionId}/**: moderators lift with step-up; the sanctioned side appeals. */
public class SanctionsResourceImpl implements SanctionsResource {

    @Inject
    SanctionService sanctions;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;
    @Inject
    ResponseMeta meta;

    @Override
    @RolesAllowed(Roles.MODERATOR)
    @RequiresAuthLevel
    public Sanction liftSanction(UUID sanctionId, SanctionLift body, String acceptLanguage) {
        return mapper.sanction(sanctions.lift(sanctionId, body.getReason(), callers.required()));
    }

    @Override
    @Authenticated
    public Appeal appealSanction(UUID sanctionId, UUID idempotencyKey, AppealCreate body, String acceptLanguage) {
        meta.status(201);
        return mapper.appeal(sanctions.appeal(sanctionId, idempotencyKey, body.getStatement(), callers.required()));
    }
}
