package org.ngplatform.profile.domain;

import java.time.OffsetDateTime;

/** One consent decision. The history is append-only; the latest row per type counts (LLD 23.1). */
public record Consent(ConsentType type, boolean granted, OffsetDateTime changedAt) {
}
