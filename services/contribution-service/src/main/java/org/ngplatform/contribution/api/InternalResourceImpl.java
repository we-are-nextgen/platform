package org.ngplatform.contribution.api;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import org.ngplatform.contribution.api.generated.model.ContributionSummary;
import org.ngplatform.contribution.api.generated.resources.InternalResource;
import org.ngplatform.contribution.application.ContributionSummaries;

import java.util.UUID;

/** /internal/v1/**: x-protection service. */
public class InternalResourceImpl implements InternalResource {

    @Inject
    ContributionSummaries summaries;

    @Override
    @RolesAllowed(Roles.SERVICE)
    public ContributionSummary getContributionSummary(UUID personId) {
        var s = summaries.summary(personId);
        var out = new ContributionSummary();
        out.setPersonId(s.personId());
        out.setVerifiedCount(s.verifiedCount());
        out.setLevel2Count(s.level2Count());
        out.setLevel3Count(s.level3Count());
        out.setProjectCount(s.projectCount());
        out.setLastVerifiedAt(s.lastVerifiedAt());
        return out;
    }
}
