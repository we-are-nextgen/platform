package org.ngplatform.trustsafety.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.trustsafety.api.generated.model.IdentityCheck;
import org.ngplatform.trustsafety.api.generated.model.IdentityCheckCreate;
import org.ngplatform.trustsafety.api.generated.resources.IdentityChecksResource;
import org.ngplatform.trustsafety.application.IdentityService;
import org.ngplatform.trustsafety.application.TrustSafetyConfig;

/** /api/v1/identity-checks/**: the signed-in person's own check; status and reasons only. */
public class IdentityChecksResourceImpl implements IdentityChecksResource {

    @Inject
    IdentityService identity;
    @Inject
    TrustSafetyConfig config;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;
    @Inject
    ResponseMeta meta;

    @Override
    @Authenticated
    public IdentityCheck startIdentityCheck(IdentityCheckCreate body, String acceptLanguage) {
        meta.status(201).noStore();
        return mapper.identityCheck(identity.start(callers.required()), config.identity().retryAfter());
    }

    @Override
    @Authenticated
    public IdentityCheck getMyIdentityCheck(String acceptLanguage) {
        meta.noStore();
        return mapper.identityCheck(identity.mine(callers.required()), config.identity().retryAfter());
    }

    @Override
    @Authenticated
    public IdentityCheck requestIdentityReview(String acceptLanguage) {
        meta.noStore();
        return mapper.identityCheck(identity.requestReview(callers.required()), config.identity().retryAfter());
    }
}
