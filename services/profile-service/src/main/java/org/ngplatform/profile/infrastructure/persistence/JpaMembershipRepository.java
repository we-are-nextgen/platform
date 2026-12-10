package org.ngplatform.profile.infrastructure.persistence;

import io.quarkus.panache.common.Parameters;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.profile.application.port.MembershipRepository;
import org.ngplatform.profile.domain.MemberRole;
import org.ngplatform.profile.domain.Membership;
import org.ngplatform.profile.domain.MembershipStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class JpaMembershipRepository implements MembershipRepository {

    private final MembershipEntities store;

    @Inject
    public JpaMembershipRepository(MembershipEntities store) {
        this.store = store;
    }

    private static final List<MembershipStatus> OPEN = List.of(MembershipStatus.INVITED, MembershipStatus.ACTIVE);
    private static final UUID MIN = new UUID(0, 0);

    @Override
    public Optional<Membership> findById(UUID id) {
        return store.findByIdOptional(id).map(JpaMembershipRepository::toDomain);
    }

    @Override
    public Optional<Membership> findOpen(UUID organisationId, UUID personId) {
        return store.find("organisationId = :org and personId = :person and status in :open",
                Parameters.with("org", organisationId).and("person", personId).and("open", OPEN))
                .firstResultOptional().map(JpaMembershipRepository::toDomain);
    }

    @Override
    public Optional<Membership> findOpenByEmail(UUID organisationId, String email) {
        return store.find("organisationId = :org and lower(invitedEmail) = lower(:email) and status in :open",
                Parameters.with("org", organisationId).and("email", email).and("open", OPEN))
                .firstResultOptional().map(JpaMembershipRepository::toDomain);
    }

    @Override
    public List<Membership> listOpenByOrganisation(UUID organisationId, UUID after, int max) {
        return store.find("organisationId = :org and status in :open and id > :after order by id",
                Parameters.with("org", organisationId).and("open", OPEN).and("after", after == null ? MIN : after))
                .page(0, max).list().stream().map(JpaMembershipRepository::toDomain).toList();
    }

    @Override
    public List<Membership> listOpenByPerson(UUID personId, UUID after, int max) {
        return store.find("personId = :person and status in :open and id > :after order by id",
                Parameters.with("person", personId).and("open", OPEN).and("after", after == null ? MIN : after))
                .page(0, max).list().stream().map(JpaMembershipRepository::toDomain).toList();
    }

    @Override
    public List<Membership> listActiveByPerson(UUID personId) {
        return store.list("personId = ?1 and status = ?2", personId, MembershipStatus.ACTIVE).stream()
                .map(JpaMembershipRepository::toDomain).toList();
    }

    @Override
    public long countActiveOwners(UUID organisationId) {
        return store.count("organisationId = ?1 and role = ?2 and status = ?3",
                organisationId, MemberRole.OWNER, MembershipStatus.ACTIVE);
    }

    @Override
    public void save(Membership m) {
        MembershipEntity e = store.findByIdOptional(m.id()).orElse(null);
        if (e == null) {
            e = new MembershipEntity();
            e.id = m.id();
            e.organisationId = m.organisationId();
            e.invitedEmail = m.invitedEmail();
            e.role = m.role();
            e.invitedBy = m.invitedBy();
            e.createdAt = m.createdAt();
            e.personId = m.personId();
            e.status = m.status();
            store.persist(e);
        } else {
            e.personId = m.personId();
            e.status = m.status();
        }
    }

    private static Membership toDomain(MembershipEntity e) {
        return new Membership(e.id, e.organisationId, e.personId, e.invitedEmail, e.role, e.status, e.invitedBy,
                e.createdAt);
    }
}
