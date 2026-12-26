package org.ngplatform.repo.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.platform.events.Inbox;
import org.ngplatform.platform.events.PlatformModule;

/** Records handled events in schema repo. */
@ApplicationScoped
@PlatformModule("repo")
public class ModuleInbox extends Inbox {

    @Inject
    public ModuleInbox(@PersistenceUnit("repo") EntityManager em, ObjectMapper mapper) {
        super(em, mapper);
    }
}
