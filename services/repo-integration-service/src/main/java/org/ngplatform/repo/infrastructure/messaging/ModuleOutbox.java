package org.ngplatform.repo.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.hibernate.orm.PersistenceUnit;
import io.smallrye.reactive.messaging.MutinyEmitter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;

/** Stores events in schema repo and sends them to exchange platform.repo. */
@ApplicationScoped
@PlatformModule("repo")
public class ModuleOutbox extends Outbox {

    @Inject
    public ModuleOutbox(@PersistenceUnit("repo") EntityManager em, ObjectMapper mapper,
                        @Channel("repo-events-out") MutinyEmitter<String> emitter) {
        super("repo", "repo-integration-service", em, mapper, emitter);
    }
}
