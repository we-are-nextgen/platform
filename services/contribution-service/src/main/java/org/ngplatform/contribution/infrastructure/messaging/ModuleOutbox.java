package org.ngplatform.contribution.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.hibernate.orm.PersistenceUnit;
import io.smallrye.reactive.messaging.MutinyEmitter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;

/** Stores events in schema contribution and sends them to exchange platform.contribution. */
@ApplicationScoped
@PlatformModule("contribution")
public class ModuleOutbox extends Outbox {

    @Inject
    public ModuleOutbox(@PersistenceUnit("contribution") EntityManager em, ObjectMapper mapper,
                        @Channel("contribution-events-out") MutinyEmitter<String> emitter) {
        super("contribution", "contribution-service", em, mapper, emitter);
    }
}
