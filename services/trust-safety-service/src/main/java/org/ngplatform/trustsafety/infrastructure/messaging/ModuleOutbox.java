package org.ngplatform.trustsafety.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.hibernate.orm.PersistenceUnit;
import io.smallrye.reactive.messaging.MutinyEmitter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;

/** Stores events in schema trust_safety and sends them to exchange platform.trust-safety. */
@ApplicationScoped
@PlatformModule("trust-safety")
public class ModuleOutbox extends Outbox {

    @Inject
    public ModuleOutbox(@PersistenceUnit("trust-safety") EntityManager em, ObjectMapper mapper,
                        @Channel("trust-safety-events-out") MutinyEmitter<String> emitter) {
        super("trust-safety", "trust-safety-service", em, mapper, emitter);
    }
}
