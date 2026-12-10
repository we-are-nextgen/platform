package org.ngplatform.profile.infrastructure.persistence;

import io.quarkus.panache.common.Parameters;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.platform.errors.PlatformException;
import org.ngplatform.platform.errors.SharedErrorCodes;
import org.ngplatform.profile.application.port.ContactRequestRepository;
import org.ngplatform.profile.domain.ContactRequest;
import org.ngplatform.profile.domain.ContactStatus;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class JpaContactRequestRepository implements ContactRequestRepository {

    private static final UUID MIN = new UUID(0, 0);

    private final ContactRequestEntities store;

    @Inject
    public JpaContactRequestRepository(ContactRequestEntities store) {
        this.store = store;
    }

    @Override
    public Optional<ContactRequest> findById(UUID id) {
        return store.findByIdOptional(id).map(JpaContactRequestRepository::toDomain);
    }

    @Override
    public boolean pendingExists(UUID recruiterId, UUID personId) {
        return store.count("recruiterId = ?1 and personId = ?2 and status = ?3",
                recruiterId, personId, ContactStatus.PENDING) > 0;
    }

    @Override
    public Optional<OffsetDateTime> lastDeclinedAt(UUID recruiterId, UUID personId) {
        return store.find("recruiterId = ?1 and personId = ?2 and status = ?3 order by decidedAt desc",
                        recruiterId, personId, ContactStatus.DECLINED)
                .firstResultOptional().map(e -> e.decidedAt);
    }

    @Override
    public long countSentSince(UUID recruiterId, OffsetDateTime since) {
        return store.count("recruiterId = ?1 and createdAt >= ?2", recruiterId, since);
    }

    @Override
    public Optional<OffsetDateTime> oldestSentSince(UUID recruiterId, OffsetDateTime since) {
        return store.find("recruiterId = ?1 and createdAt >= ?2 order by createdAt", recruiterId, since)
                .firstResultOptional().map(e -> e.createdAt);
    }

    @Override
    public List<ContactRequest> listFor(UUID personId, Direction direction, ContactStatus status, UUID after, int max) {
        String who = direction == null ? "(recruiterId = :me or personId = :me)"
                : direction == Direction.SENT ? "recruiterId = :me" : "personId = :me";
        Parameters params = Parameters.with("me", personId).and("after", after == null ? MIN : after);
        String query = who + " and id > :after";
        if (status != null) {
            query += " and status = :status";
            params = params.and("status", status);
        }
        return store.find(query + " order by id", params).page(0, max).list().stream()
                .map(JpaContactRequestRepository::toDomain).toList();
    }

    @Override
    public List<ContactRequest> listPendingExpiredBefore(OffsetDateTime now, int max) {
        return store.find("status = ?1 and expiresAt <= ?2 order by expiresAt", ContactStatus.PENDING, now)
                .page(0, max).list().stream().map(JpaContactRequestRepository::toDomain).toList();
    }

    @Override
    public void save(ContactRequest r) {
        ContactRequestEntity e = store.findByIdOptional(r.id()).orElse(null);
        if (e == null) {
            e = new ContactRequestEntity();
            e.id = r.id();
            e.recruiterId = r.recruiterId();
            e.organisationId = r.organisationId();
            e.personId = r.personId();
            e.message = r.message();
            e.expiresAt = r.expiresAt();
            e.createdAt = r.createdAt();
            copy(r, e);
            store.persist(e);
        } else {
            if (e.version != r.version()) {
                throw new PlatformException(SharedErrorCodes.PRECONDITION_FAILED, 412, "The request changed meanwhile");
            }
            copy(r, e);
        }
        store.flush();
        r.versionIs(e.version);
    }

    private static void copy(ContactRequest r, ContactRequestEntity e) {
        e.status = r.status();
        e.releasedEmail = r.releasedEmail();
        e.releasedLinks = new java.util.ArrayList<>(r.releasedLinks());
        e.decidedAt = r.decidedAt();
    }

    private static ContactRequest toDomain(ContactRequestEntity e) {
        return new ContactRequest(e.id, e.recruiterId, e.organisationId, e.personId, e.message, e.status,
                e.releasedEmail, e.releasedLinks, e.decidedAt, e.expiresAt, e.version, e.createdAt);
    }
}
