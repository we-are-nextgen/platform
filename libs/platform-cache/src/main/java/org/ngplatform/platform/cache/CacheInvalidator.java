package org.ngplatform.platform.cache;

import io.quarkus.cache.Cache;
import io.quarkus.cache.CacheManager;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Optional;

/**
 * Invalidation from event consumers (LLD 13): each pod's exclusive invalidation queue calls this when an
 * event changes cached data, for example OrganisationChanged clears profile.organisation-summary.
 */
@ApplicationScoped
public class CacheInvalidator {

    private final CacheManager caches;

    @Inject
    public CacheInvalidator(CacheManager caches) {
        this.caches = caches;
    }

    public void invalidate(String cacheName, Object key) {
        cache(cacheName).ifPresent(c -> c.invalidate(key).await().indefinitely());
    }

    public void invalidateAll(String cacheName) {
        cache(cacheName).ifPresent(c -> c.invalidateAll().await().indefinitely());
    }

    private Optional<Cache> cache(String name) {
        return caches.getCache(name);
    }
}
