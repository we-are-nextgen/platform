package org.ngplatform.platform.events;

import io.quarkus.arc.All;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.function.Consumer;

/**
 * Runs the outbox of every module in this deployment (LLD 6, D37). Each module has its own transaction on its own
 * database schema, and a failure in one does not stop the others.
 */
@ApplicationScoped
public class OutboxRelay {

    private static final Logger LOG = Logger.getLogger(OutboxRelay.class);

    private final List<Outbox> modules;
    private final EventsConfig config;

    @Inject
    public OutboxRelay(@All List<Outbox> modules, EventsConfig config) {
        this.modules = modules;
        this.config = config;
    }

    @Scheduled(every = "${platform.events.relay-interval:0.5s}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void relay() {
        forEachModule(m -> m.relay(config.relayBatchSize()));
    }

    @Scheduled(cron = "${platform.events.cleanup-cron:0 17 3 * * ?}")
    void cleanUp() {
        OffsetDateTime now = OffsetDateTime.now();
        forEachModule(m -> m.cleanUp(now.minus(config.outboxRetention()), now.minus(config.inboxRetention())));
    }

    private void forEachModule(Consumer<Outbox> action) {
        for (Outbox module : modules) {
            try {
                action.accept(module);
            } catch (RuntimeException e) {
                LOG.errorf(e, "Outbox run of module %s failed; retried on the next run", module.context());
            }
        }
    }
}
