package org.ngplatform.profile.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.hibernate.orm.PersistenceUnit;
import io.smallrye.reactive.messaging.MutinyEmitter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;

/** Stores events in schema profile and sends them to exchange platform.profile. */
@ApplicationScoped
@PlatformModule("profile")
public class ModuleOutbox extends Outbox {

    @Inject
    public ModuleOutbox(@PersistenceUnit("profile") EntityManager em, ObjectMapper mapper,
                        @Channel("profile-events-out") MutinyEmitter<String> emitter) {
        super("profile", "profile-service", em, mapper, emitter);
    }
}
