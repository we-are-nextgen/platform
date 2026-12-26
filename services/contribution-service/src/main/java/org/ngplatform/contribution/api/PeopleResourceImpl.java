package org.ngplatform.contribution.api;

import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import org.ngplatform.contribution.api.generated.model.PublicContributionPage;
import org.ngplatform.contribution.api.generated.resources.PeopleResource;
import org.ngplatform.contribution.application.ContributionQueries;

import java.util.UUID;

/** /api/v1/people/{personId}/contributions: x-protection public. */
public class PeopleResourceImpl implements PeopleResource {

    @Inject
    ContributionQueries queries;
    @Inject
    ApiMapper mapper;

    @Override
    @PermitAll
    public PublicContributionPage listPublicContributions(UUID personId, String cursor, Integer limit,
                                                          String acceptLanguage) {
        return mapper.publicPage(queries.publicFor(personId, cursor, limit));
    }
}
