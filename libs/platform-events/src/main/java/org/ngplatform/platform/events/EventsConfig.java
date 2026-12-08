package org.ngplatform.platform.events;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.time.Duration;

/** platform.events.* settings (LLD 6, 8). The service context itself is platform.context. */
@ConfigMapping(prefix = "platform.events")
public interface EventsConfig {

    /** CloudEvents source; defaults to /platform/&lt;quarkus.application.name&gt;. */
    @WithDefault("/platform/${quarkus.application.name}")
    String source();

    /** Rows taken per relay run. */
    @WithDefault("100")
    int relayBatchSize();

    /** Published rows are deleted after this time (7 days, LLD 6). */
    @WithDefault("P7D")
    Duration outboxRetention();

    /** Handled-event records are deleted after this time; must exceed the broker's redelivery window. */
    @WithDefault("P14D")
    Duration inboxRetention();
}
