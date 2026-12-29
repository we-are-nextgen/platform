package org.ngplatform.skill.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.hibernate.orm.PersistenceUnit;
import io.smallrye.reactive.messaging.MutinyEmitter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;

/** Stores events in schema skill and sends them to exchange platform.skill. */
@ApplicationScoped
@PlatformModule("skill")
public class ModuleOutbox extends Outbox {

    @Inject
    public ModuleOutbox(@PersistenceUnit("skill") EntityManager em, ObjectMapper mapper,
                        @Channel("skill-events-out") MutinyEmitter<String> emitter) {
        super("skill", "skill-service", em, mapper, emitter);
    }
}
