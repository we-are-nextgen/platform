package org.ngplatform.contribution.application.port;

import java.util.Optional;
import java.util.UUID;

/** Remembers the result of a create call so a retry with the same Idempotency-Key returns it (24 hours). */
public interface IdempotencyStore {

    Optional<UUID> find(UUID key, String operation, String caller);

    void remember(UUID key, String operation, String caller, UUID resultId);
}
