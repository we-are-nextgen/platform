package org.ngplatform.platform.cache;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CacheSettingsCheckTest {

    @Test
    void caffeineCacheNeedsExpiryAndSize() {
        Map<String, String> config = Map.of(
                "quarkus.cache.caffeine.\"skill.taxonomy\".expire-after-write", "PT1H",
                "quarkus.cache.caffeine.\"skill.taxonomy\".maximum-size", "5000",
                "quarkus.cache.caffeine.\"person-context\".expire-after-write", "PT60S");

        List<String> missing = CacheSettingsCheck.missingSettings(
                List.of("skill.taxonomy", "person-context"), k -> Optional.ofNullable(config.get(k)));

        assertEquals(List.of("person-context: quarkus.cache.caffeine.\"person-context\".maximum-size is not set"), missing);
    }

    @Test
    void redisCacheNeedsExpiryOnly() {
        Map<String, String> config = Map.of(
                "quarkus.cache.redis.\"project.public-listing\".expire-after-write", "PT2M");
        assertTrue(CacheSettingsCheck.missingSettings(List.of("project.public-listing"),
                k -> Optional.ofNullable(config.get(k))).isEmpty());
    }
}
