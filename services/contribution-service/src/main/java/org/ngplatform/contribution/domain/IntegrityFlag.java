package org.ngplatform.contribution.domain;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * A finding of the integrity checks, for moderators (LLD 23.3). attestationId is set for flags about an
 * attestation (RECIPROCITY, VERIFIER_QUOTA). A moderator clears or confirms an OPEN flag once.
 */
public record IntegrityFlag(UUID id, UUID contributionId, IntegrityFlagKind kind, Map<String, Object> detail,
                            IntegrityFlagStatus status, UUID attestationId, OffsetDateTime createdAt) {

    public IntegrityFlag {
        Objects.requireNonNull(id);
        Objects.requireNonNull(contributionId);
        Objects.requireNonNull(kind);
        Objects.requireNonNull(status);
        detail = detail == null ? Map.of() : Map.copyOf(detail);
    }

    public static IntegrityFlag raise(UUID id, UUID contributionId, IntegrityFlagKind kind,
                                      Map<String, Object> detail, OffsetDateTime now) {
        return new IntegrityFlag(id, contributionId, kind, detail, IntegrityFlagStatus.OPEN, null, now);
    }

    public static IntegrityFlag raise(UUID id, UUID contributionId, IntegrityFlagKind kind,
                                      Map<String, Object> detail, UUID attestationId, OffsetDateTime now) {
        return new IntegrityFlag(id, contributionId, kind, detail, IntegrityFlagStatus.OPEN, attestationId, now);
    }

    public boolean isOpen() {
        return status == IntegrityFlagStatus.OPEN;
    }

    /** The flag as shown to people who are not staff: kind and status, without the detail. */
    public IntegrityFlag withoutDetail() {
        return new IntegrityFlag(id, contributionId, kind, Map.of(), status, attestationId, createdAt);
    }
}
