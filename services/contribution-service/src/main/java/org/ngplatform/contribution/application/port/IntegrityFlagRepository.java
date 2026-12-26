package org.ngplatform.contribution.application.port;

import org.ngplatform.contribution.domain.IntegrityFlag;
import org.ngplatform.contribution.domain.IntegrityFlagKind;
import org.ngplatform.contribution.domain.IntegrityFlagStatus;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Integrity flags (schema contribution), raised by the checks and decided by moderators. */
public interface IntegrityFlagRepository {

    void add(IntegrityFlag flag);

    Optional<IntegrityFlag> findFlag(UUID id);

    /** Flags ordered by ID, optionally of one status and kind. */
    List<IntegrityFlag> list(IntegrityFlagStatus status, IntegrityFlagKind kind, UUID after, int max);

    /** OPEN flags of each contribution. */
    Map<UUID, List<IntegrityFlag>> open(Collection<UUID> contributionIds);

    /** A moderator's decision: CLEARED or CONFIRMED. */
    void resolve(UUID flagId, IntegrityFlagStatus status, UUID resolvedBy, String comment, OffsetDateTime at);
}
