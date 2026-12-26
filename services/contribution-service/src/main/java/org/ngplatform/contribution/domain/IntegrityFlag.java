package org.ngplatform.contribution.domain;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** A finding of the integrity checks, for moderators (LLD 23.3). */
public record IntegrityFlag(UUID id, UUID contributionId, IntegrityFlagKind kind, Map<String, Object> detail,
                            IntegrityFlagStatus status, OffsetDateTime createdAt) {

    public IntegrityFlag {
        Objects.requireNonNull(id);
        Objects.requireNonNull(contributionId);
        Objects.requireNonNull(kind);
        detail = detail == null ? Map.of() : Map.copyOf(detail);
    }

    public static IntegrityFlag raise(UUID id, UUID contributionId, IntegrityFlagKind kind,
                                      Map<String, Object> detail, OffsetDateTime now) {
        return new IntegrityFlag(id, contributionId, kind, detail, IntegrityFlagStatus.OPEN, now);
    }
}
