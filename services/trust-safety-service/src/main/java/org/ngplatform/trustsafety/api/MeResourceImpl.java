package org.ngplatform.trustsafety.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import org.ngplatform.trustsafety.api.generated.model.SanctionPage;
import org.ngplatform.trustsafety.api.generated.resources.MeResource;
import org.ngplatform.trustsafety.application.SanctionService;

/** /api/v1/me/sanctions: sanctions on the caller and on organisations they own. */
public class MeResourceImpl implements MeResource {

    @Inject
    SanctionService sanctions;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;

    @Override
    @Authenticated
    public SanctionPage listMySanctions(String cursor, Integer limit, String acceptLanguage) {
        return mapper.sanctions(sanctions.mine(callers.required(), cursor, limit));
    }
}
