package org.ngplatform.contribution.application.port;

import org.ngplatform.contribution.domain.Dispute;

import java.util.Optional;
import java.util.UUID;

/** Disputes (schema contribution); at most one OPEN dispute per contribution. */
public interface DisputeRepository {

    void add(Dispute dispute);

    Optional<Dispute> findDispute(UUID id);

    Optional<Dispute> open(UUID contributionId);

    /** Stores the outcome: status, case ID and resolution time. */
    void update(Dispute dispute);
}
