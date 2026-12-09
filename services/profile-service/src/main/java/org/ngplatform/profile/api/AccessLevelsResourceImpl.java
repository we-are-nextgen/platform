package org.ngplatform.profile.api;

import io.quarkus.security.Authenticated;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import org.ngplatform.platform.security.RequiresAuthLevel;
import org.ngplatform.profile.api.generated.model.AccessLevelChange;
import org.ngplatform.profile.api.generated.model.AccessLevelGrant;
import org.ngplatform.profile.api.generated.model.AccessLevelGrantPage;
import org.ngplatform.profile.api.generated.resources.AccessLevelsResource;
import org.ngplatform.profile.application.AccessLevelService;

import java.util.UUID;

/** Access levels granted by hand (D17). */
public class AccessLevelsResourceImpl implements AccessLevelsResource {

    @Inject
    AccessLevelService accessLevels;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;

    /** x-protection: staff platform-admin, step-up. */
    @Override
    @RolesAllowed(Roles.PLATFORM_ADMIN)
    @RequiresAuthLevel
    public AccessLevelGrant setAccessLevel(UUID orgId, AccessLevelChange change, String acceptLanguage) {
        return mapper.grant(accessLevels.grant(orgId, callers.required(), mapper.level(change.getLevel()),
                change.getReason(), change.getValidUntil()));
    }

    /** x-protection: org-role OWNER (also open to staff). */
    @Override
    @Authenticated
    public AccessLevelGrantPage listAccessLevelGrants(UUID orgId, String cursor, Integer limit,
                                                      String acceptLanguage) {
        return mapper.grantPage(accessLevels.history(orgId, callers.required(), cursor, limit));
    }
}
