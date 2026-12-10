package org.ngplatform.platform.cache;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Rule of LLD 13: every cache has an expiry and a maximum size, so no cache grows without bound or
 * serves stale data forever. Caffeine caches need both; Redis caches need an expiry (size is bounded by
 * Redis itself with allkeys-lru).
 */
public final class CacheSettingsCheck {

    private CacheSettingsCheck() {
    }

    /**
     * @param cacheNames the caches in use
     * @param config     looks up a configuration property
     * @return one message per missing setting; empty when every cache is configured
     */
    public static List<String> missingSettings(Collection<String> cacheNames, Function<String, Optional<String>> config) {
        List<String> missing = new ArrayList<>();
        for (String name : cacheNames.stream().sorted().toList()) {
            String caffeine = "quarkus.cache.caffeine.\"" + name + "\".";
            String redis = "quarkus.cache.redis.\"" + name + "\".";
            boolean isRedis = config.apply("quarkus.cache.type").map("redis"::equals).orElse(false)
                    || config.apply(redis + "expire-after-write").isPresent();
            if (isRedis) {
                if (config.apply(redis + "expire-after-write").isEmpty()) {
                    missing.add(name + ": " + redis + "expire-after-write is not set");
                }
                continue;
            }
            boolean expiry = config.apply(caffeine + "expire-after-write").isPresent()
                    || config.apply(caffeine + "expire-after-access").isPresent();
            if (!expiry) {
                missing.add(name + ": " + caffeine + "expire-after-write is not set");
            }
            if (config.apply(caffeine + "maximum-size").isEmpty()) {
                missing.add(name + ": " + caffeine + "maximum-size is not set");
            }
        }
        return missing;
    }
}
