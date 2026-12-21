package org.ngplatform.project.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.hibernate.orm.PersistenceUnit;
import io.smallrye.reactive.messaging.MutinyEmitter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;

/** Stores events in schema project and sends them to exchange platform.project. */
@ApplicationScoped
@PlatformModule("project")
public class ModuleOutbox extends Outbox {

    @Inject
    public ModuleOutbox(@PersistenceUnit("project") EntityManager em, ObjectMapper mapper,
                        @Channel("project-events-out") MutinyEmitter<String> emitter) {
        super("project", "project-service", em, mapper, emitter);
    }
}
