package org.ngplatform.reward.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import org.ngplatform.platform.security.RequiresAuthLevel;
import org.ngplatform.reward.api.generated.model.CodePool;
import org.ngplatform.reward.api.generated.model.CodeUpload;
import org.ngplatform.reward.api.generated.model.CodeUploadResult;
import org.ngplatform.reward.api.generated.resources.CodePoolsResource;
import org.ngplatform.reward.application.FundingService;
import org.ngplatform.reward.application.Views;

import java.util.UUID;

/** /api/v1/code-pools/{poolId}/**: the funder's owners (changes) and members (counts). Never returns code values. */
public class CodePoolsResourceImpl implements CodePoolsResource {

    @Inject
    FundingService funding;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;

    @Override
    @Authenticated
    public CodePool getCodePool(UUID poolId, String acceptLanguage) {
        return mapper.pool(funding.pool(poolId, callers.required()));
    }

    @Override
    @Authenticated
    public Response revokeCode(UUID poolId, UUID codeId, String acceptLanguage) {
        funding.revoke(poolId, codeId, callers.required());
        return Response.noContent().build();
    }

    @Override
    @Authenticated
    @RequiresAuthLevel
    public CodeUploadResult uploadCodes(UUID poolId, CodeUpload upload, String acceptLanguage) {
        var codes = upload.getCodes().stream()
                .map(c -> new Views.CodeInput(c.getValue(), c.getExpiresAt(), c.getValueHint())).toList();
        return mapper.upload(funding.upload(poolId, callers.required(), codes));
    }
}
