package org.ngplatform.profile.application;

import io.quarkus.cache.CacheInvalidate;
import io.quarkus.cache.CacheResult;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.profile.application.Views.OrganisationSummary;
import org.ngplatform.profile.application.port.OrganisationRepository;
import org.ngplatform.profile.domain.ProfileErrors;

import java.util.UUID;

/** Cached public organisation summaries (cache profile.organisation-summary, Redis, LLD 13 and 23.1). */
@ApplicationScoped
public class OrganisationQueries {

    public static final String CACHE = "profile.organisation-summary";

    private final OrganisationRepository organisations;

    @Inject
    public OrganisationQueries(OrganisationRepository organisations) {
        this.organisations = organisations;
    }

    @CacheResult(cacheName = CACHE)
    @Transactional
    public OrganisationSummary summary(UUID organisationId) {
        return organisations.findById(organisationId).map(OrganisationSummary::of)
                .orElseThrow(() -> Errors.notFound(ProfileErrors.ORGANISATION_NOT_FOUND, "No organisation " + organisationId));
    }

    @CacheInvalidate(cacheName = CACHE)
    public void evict(UUID organisationId) {
        // the annotation does the work
    }
}
