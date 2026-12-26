package org.ngplatform.contribution.api;

import jakarta.annotation.security.RolesAllowed;
import org.ngplatform.contribution.api.generated.model.FlagResolution;
import org.ngplatform.contribution.api.generated.model.IntegrityFlag;
import org.ngplatform.contribution.api.generated.model.IntegrityFlagKind;
import org.ngplatform.contribution.api.generated.model.IntegrityFlagPage;
import org.ngplatform.contribution.api.generated.resources.IntegrityFlagsResource;

import java.util.UUID;

/** /api/v1/integrity-flags/**: x-protection staff moderator. Step 3c. */
public class IntegrityFlagsResourceImpl implements IntegrityFlagsResource {

    @Override
    @RolesAllowed(Roles.MODERATOR)
    public IntegrityFlagPage listIntegrityFlags(String status, IntegrityFlagKind kind, String cursor, Integer limit,
                                                String acceptLanguage) {
        throw NotBuiltYet.operation("listIntegrityFlags");
    }

    @Override
    @RolesAllowed(Roles.MODERATOR)
    public IntegrityFlag resolveIntegrityFlag(UUID flagId, FlagResolution resolution, String acceptLanguage) {
        throw NotBuiltYet.operation("resolveIntegrityFlag");
    }
}
