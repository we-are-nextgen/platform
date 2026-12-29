package org.ngplatform.reward.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.platform.events.Inbox;
import org.ngplatform.platform.events.PlatformModule;

/** Records handled events in schema reward. */
@ApplicationScoped
@PlatformModule("reward")
public class ModuleInbox extends Inbox {

    @Inject
    public ModuleInbox(@PersistenceUnit("reward") EntityManager em, ObjectMapper mapper) {
        super(em, mapper);
    }
}
