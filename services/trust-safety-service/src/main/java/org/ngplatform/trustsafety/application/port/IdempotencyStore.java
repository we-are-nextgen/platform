package org.ngplatform.trustsafety.application.port;

import java.util.Optional;
import java.util.UUID;

/** Remembers the result of a call so a retry with the same Idempotency-Key returns it (24 hours, LLD 2). */
public interface IdempotencyStore {

    Optional<UUID> find(UUID key, String operation, String caller);

    void remember(UUID key, String operation, String caller, UUID resultId);
}
