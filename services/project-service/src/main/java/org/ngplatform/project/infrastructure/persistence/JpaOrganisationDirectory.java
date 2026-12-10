package org.ngplatform.project.infrastructure.persistence;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.project.application.port.OrganisationDirectory;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class JpaOrganisationDirectory implements OrganisationDirectory {

    private final OrganisationEntities store;
    private final Clock clock;

    @Inject
    public JpaOrganisationDirectory(OrganisationEntities store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    @Override
    public Optional<OrganisationInfo> find(UUID organisationId) {
        return store.findByIdOptional(organisationId).map(e -> new OrganisationInfo(e.id, e.name, e.status));
    }

    @Override
    public Map<UUID, String> names(Collection<UUID> organisationIds) {
        Map<UUID, String> names = new HashMap<>();
        if (!organisationIds.isEmpty()) {
            store.find("id in ?1", organisationIds).list().forEach(e -> names.put(e.id, e.name));
        }
        return names;
    }

    @Override
    public void save(OrganisationInfo o) {
        OrganisationEntity e = store.findByIdOptional(o.id()).orElse(null);
        boolean created = e == null;
        if (created) {
            e = new OrganisationEntity();
            e.id = o.id();
        }
        e.name = o.name();
        e.status = o.status();
        e.updatedAt = OffsetDateTime.now(clock);
        if (created) {
            store.persist(e);
        }
    }
}
