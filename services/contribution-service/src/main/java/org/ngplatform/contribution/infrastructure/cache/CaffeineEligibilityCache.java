package org.ngplatform.contribution.infrastructure.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.contribution.application.ContributionConfig;
import org.ngplatform.contribution.application.port.EligibilityCache;

import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * contribution.verifier-eligibility in process (LLD 23.3: Caffeine, 5 minutes). The service's quarkus-cache backend
 * is Redis for contribution.person-summary, and one process has one backend, so this cache uses Caffeine directly
 * (it comes with quarkus-cache), with its expiry and size from contribution.cache.verifier-eligibility.
 */
@ApplicationScoped
public class CaffeineEligibilityCache implements EligibilityCache {

    private record Key(UUID verifierId, UUID contributionId, int versionNumber) {
    }

    private final Cache<Key, Boolean> cache;

    @Inject
    public CaffeineEligibilityCache(ContributionConfig config) {
        var settings = config.cache().verifierEligibility();
        this.cache = Caffeine.newBuilder().expireAfterWrite(settings.expireAfterWrite())
                .maximumSize(settings.maximumSize()).build();
    }

    @Override
    public boolean eligible(UUID verifierId, UUID contributionId, int versionNumber, BooleanSupplier check) {
        return cache.get(new Key(verifierId, contributionId, versionNumber), k -> check.getAsBoolean());
    }
}
