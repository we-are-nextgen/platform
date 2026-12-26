package org.ngplatform.contribution.api;

import jakarta.annotation.security.RolesAllowed;
import org.ngplatform.contribution.api.generated.model.ContributionSummary;
import org.ngplatform.contribution.api.generated.resources.InternalResource;

import java.util.UUID;

/** /internal/v1/**: x-protection service. Step 3d. */
public class InternalResourceImpl implements InternalResource {

    @Override
    @RolesAllowed(Roles.SERVICE)
    public ContributionSummary getContributionSummary(UUID personId) {
        throw NotBuiltYet.operation("getContributionSummary");
    }
}
