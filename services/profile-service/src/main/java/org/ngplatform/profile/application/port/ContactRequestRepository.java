package org.ngplatform.profile.application.port;

import org.ngplatform.profile.domain.ContactRequest;
import org.ngplatform.profile.domain.ContactStatus;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ContactRequestRepository {

    enum Direction { SENT, RECEIVED }

    Optional<ContactRequest> findById(UUID id);

    boolean pendingExists(UUID recruiterId, UUID personId);

    Optional<OffsetDateTime> lastDeclinedAt(UUID recruiterId, UUID personId);

    long countSentSince(UUID recruiterId, OffsetDateTime since);

    Optional<OffsetDateTime> oldestSentSince(UUID recruiterId, OffsetDateTime since);

    /** The person's requests, sent or received (both when direction is null), ordered by ID. */
    List<ContactRequest> listFor(UUID personId, Direction direction, ContactStatus status, UUID after, int max);

    List<ContactRequest> listPendingExpiredBefore(OffsetDateTime now, int max);

    void save(ContactRequest request);
}
