package org.ngplatform.profile.infrastructure.persistence;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.platform.errors.PlatformException;
import org.ngplatform.platform.errors.SharedErrorCodes;
import org.ngplatform.profile.application.port.OrganisationRepository;
import org.ngplatform.profile.domain.Organisation;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class JpaOrganisationRepository implements OrganisationRepository {

    private final OrganisationEntities store;
    private final Clock clock;

    @Inject
    public JpaOrganisationRepository(OrganisationEntities store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    @Override
    public Optional<Organisation> findById(UUID id) {
        return store.findByIdOptional(id).map(e -> new Organisation(e.id, e.name, e.type, e.registrationNumber, e.country,
                e.website, e.description, e.status, e.vettedAt, e.version, e.createdAt));
    }

    @Override
    public void save(Organisation o) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        OrganisationEntity e = store.findByIdOptional(o.id()).orElse(null);
        if (e == null) {
            e = new OrganisationEntity();
            e.id = o.id();
            e.type = o.type();
            e.createdAt = o.createdAt();
            copy(o, e, now);
            store.persist(e);
        } else {
            if (e.version != o.version()) {
                throw new PlatformException(SharedErrorCodes.PRECONDITION_FAILED, 412, "The organisation changed meanwhile");
            }
            copy(o, e, now);
        }
        store.flush();
        o.versionIs(e.version);
    }

    private static void copy(Organisation o, OrganisationEntity e, OffsetDateTime now) {
        e.name = o.name();
        e.registrationNumber = o.registrationNumber();
        e.country = o.country();
        e.website = o.website();
        e.description = o.description();
        e.status = o.status();
        e.vettedAt = o.vettedAt();
        e.updatedAt = now;
    }
}
