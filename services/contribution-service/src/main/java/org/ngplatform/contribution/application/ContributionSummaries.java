package org.ngplatform.contribution.application;

import io.quarkus.cache.CacheResult;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.contribution.application.Views.PersonSummary;
import org.ngplatform.contribution.application.port.ContributionRepository;

import java.util.UUID;

/**
 * GET /internal/v1/people/{personId}/contribution-summary (x-protection service): the person's VERIFIED records,
 * whatever their visibility, cached in contribution.person-summary.
 */
@ApplicationScoped
public class ContributionSummaries {

    public static final String CACHE = "contribution.person-summary";

    private final ContributionRepository contributions;

    @Inject
    public ContributionSummaries(ContributionRepository contributions) {
        this.contributions = contributions;
    }

    /** REQUIRES_NEW: the cache may call this on another thread than the caller's (CLAUDE.md, caches). */
    @CacheResult(cacheName = CACHE)
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public PersonSummary summary(UUID personId) {
        return contributions.summary(personId);
    }
}
