package org.ngplatform.platform.cache;

import io.quarkus.cache.CacheManager;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.config.ConfigProvider;
import org.jboss.logging.Logger;

import java.util.List;

/**
 * Fails start-up when a cache has no expiry or size (LLD 13). Set platform.cache.check=warn to only log,
 * for example in local development. Caches that Quarkus extensions own are listed in platform.cache.ignored
 * (default qute-cache) and not checked.
 */
@ApplicationScoped
public class CacheStartupCheck {

    private static final Logger LOG = Logger.getLogger(CacheStartupCheck.class);

    void onStart(@Observes StartupEvent event, CacheManager caches) {
        Config config = ConfigProvider.getConfig();
        List<String> ignored = config.getOptionalValues("platform.cache.ignored", String.class)
                .orElse(List.of("qute-cache"));
        List<String> names = caches.getCacheNames().stream().filter(n -> !ignored.contains(n)).toList();
        List<String> missing = CacheSettingsCheck.missingSettings(names,
                key -> config.getOptionalValue(key, String.class));
        if (missing.isEmpty()) {
            return;
        }
        String message = "Cache settings missing (LLD 13): " + String.join("; ", missing);
        if ("warn".equals(config.getOptionalValue("platform.cache.check", String.class).orElse("fail"))) {
            LOG.warn(message);
        } else {
            throw new IllegalStateException(message);
        }
    }
}
