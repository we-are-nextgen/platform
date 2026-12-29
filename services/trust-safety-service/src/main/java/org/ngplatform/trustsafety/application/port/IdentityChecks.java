package org.ngplatform.trustsafety.application.port;

import org.ngplatform.trustsafety.domain.IdentityCheck;

import java.util.Optional;
import java.util.UUID;

/** One identity check per person. */
public interface IdentityChecks {

    void save(IdentityCheck c);

    void update(IdentityCheck c);

    Optional<IdentityCheck> ofPerson(UUID personId);

    /** Reads the person's check for an update in this transaction. */
    Optional<IdentityCheck> lock(UUID personId);

    /** PersonErased: the check is deleted. */
    void erase(UUID personId);
}
