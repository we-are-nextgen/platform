package org.ngplatform.profile.infrastructure.persistence;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.platform.errors.PlatformException;
import org.ngplatform.platform.errors.SharedErrorCodes;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.profile.application.port.PersonRepository;
import org.ngplatform.profile.domain.Consent;
import org.ngplatform.profile.domain.Person;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class JpaPersonRepository implements PersonRepository {

    private final PersonEntities store;
    private final Clock clock;

    @Inject
    public JpaPersonRepository(PersonEntities store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    @Override
    public Optional<Person> findById(UUID id) {
        return store.findByIdOptional(id).map(this::toDomain);
    }

    @Override
    public Optional<Person> findBySubject(String keycloakSubject) {
        return store.find("keycloakSubject", keycloakSubject).firstResultOptional().map(this::toDomain);
    }

    @Override
    public void save(Person p) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        PersonEntity e = store.findByIdOptional(p.id()).orElse(null);
        if (e == null) {
            e = new PersonEntity();
            e.id = p.id();
            e.keycloakSubject = p.keycloakSubject();
            e.createdAt = p.createdAt();
            copy(p, e, now);
            store.persist(e);
        } else {
            if (e.version != p.version()) {
                throw new PlatformException(SharedErrorCodes.PRECONDITION_FAILED, 412, "The profile changed meanwhile");
            }
            copy(p, e, now);
        }
        for (Consent c : p.takeNewConsents()) {
            ConsentEntity ce = new ConsentEntity();
            ce.id = Ids.newId();
            ce.personId = p.id();
            ce.type = c.type();
            ce.granted = c.granted();
            ce.changedAt = c.changedAt();
            store.getEntityManager().persist(ce);
        }
        store.flush();
        p.versionIs(e.version);
    }

    private static void copy(Person p, PersonEntity e, OffsetDateTime now) {
        e.displayName = p.displayName();
        e.headline = p.headline();
        e.bio = p.bio();
        e.country = p.country();
        e.city = p.city();
        e.photoUrl = p.photoUrl();
        e.locale = p.locale();
        e.timeZone = p.timeZone();
        e.persona = p.persona();
        e.domainId = p.domainId();
        e.jobRoleIds.clear();
        e.jobRoleIds.addAll(p.jobRoleIds());
        e.adultDeclaredAt = p.adultDeclaredAt();
        e.termsVersion = p.termsVersion();
        e.termsAcceptedAt = p.termsAcceptedAt();
        e.status = p.status();
        e.profileCompletedAt = p.profileCompletedAt();
        e.updatedAt = now;
    }

    private Person toDomain(PersonEntity e) {
        List<Consent> current = store.getEntityManager().createQuery("""
                        select c from ConsentEntity c
                        where c.personId = :person and c.changedAt = (
                            select max(c2.changedAt) from ConsentEntity c2
                            where c2.personId = c.personId and c2.type = c.type)
                        """, ConsentEntity.class)
                .setParameter("person", e.id)
                .getResultList().stream()
                .map(c -> new Consent(c.type, c.granted, c.changedAt))
                .toList();
        return new Person(e.id, e.keycloakSubject, e.displayName, e.headline, e.bio, e.country, e.city, e.photoUrl,
                e.locale, e.timeZone, e.persona, e.domainId, List.copyOf(e.jobRoleIds), e.adultDeclaredAt,
                e.termsVersion, e.termsAcceptedAt, e.status, e.profileCompletedAt, current, e.version, e.createdAt);
    }
}
