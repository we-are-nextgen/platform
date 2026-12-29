package org.ngplatform.reward.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.hibernate.orm.PersistenceUnit;
import io.smallrye.reactive.messaging.MutinyEmitter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;

/** Stores events in schema reward and sends them to exchange platform.reward. */
@ApplicationScoped
@PlatformModule("reward")
public class ModuleOutbox extends Outbox {

    @Inject
    public ModuleOutbox(@PersistenceUnit("reward") EntityManager em, ObjectMapper mapper,
                        @Channel("reward-events-out") MutinyEmitter<String> emitter) {
        super("reward", "reward-service", em, mapper, emitter);
    }
}
