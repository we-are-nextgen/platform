package ${package}.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.hibernate.orm.PersistenceUnit;
import io.smallrye.reactive.messaging.MutinyEmitter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;

/** Stores events in schema ${serviceName.replace('-', '_')} and sends them to exchange platform.${serviceName}. */
@ApplicationScoped
@PlatformModule("${serviceName}")
public class ModuleOutbox extends Outbox {

    @Inject
    public ModuleOutbox(@PersistenceUnit("${serviceName}") EntityManager em, ObjectMapper mapper,
                        @Channel("${serviceName}-events-out") MutinyEmitter<String> emitter) {
        super("${serviceName}", "${artifactId}", em, mapper, emitter);
    }
}
