package org.ngplatform.profile.infrastructure.persistence;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.profile.application.port.AccessLevelRepository;
import org.ngplatform.profile.domain.AccessLevelGrant;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class JpaAccessLevelRepository implements AccessLevelRepository {

    private final AccessLevelGrantEntities store;

    @Inject
    public JpaAccessLevelRepository(AccessLevelGrantEntities store) {
        this.store = store;
    }

    private static final UUID MIN = new UUID(0, 0);

    @Override
    public void append(AccessLevelGrant g) {
        AccessLevelGrantEntity e = new AccessLevelGrantEntity();
        e.id = g.id();
        e.organisationId = g.organisationId();
        e.level = g.level();
        e.source = g.source();
        e.grantedBy = g.grantedBy();
        e.reason = g.reason();
        e.validFrom = g.validFrom();
        e.validUntil = g.validUntil();
        store.persist(e);
    }

    @Override
    public List<AccessLevelGrant> all(UUID organisationId) {
        return store.list("organisationId = ?1 order by id", organisationId).stream()
                .map(JpaAccessLevelRepository::toDomain).toList();
    }

    @Override
    public List<AccessLevelGrant> list(UUID organisationId, UUID after, int max) {
        return store.find("organisationId = ?1 and id > ?2 order by id", organisationId, after == null ? MIN : after)
                .page(0, max).list().stream().map(JpaAccessLevelRepository::toDomain).toList();
    }

    private static AccessLevelGrant toDomain(AccessLevelGrantEntity e) {
        return new AccessLevelGrant(e.id, e.organisationId, e.level, e.source, e.grantedBy, e.reason, e.validFrom,
                e.validUntil);
    }
}
