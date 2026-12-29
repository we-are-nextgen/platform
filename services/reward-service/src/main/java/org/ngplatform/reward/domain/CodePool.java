package org.ngplatform.reward.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

/** The funder's codes for one commitment (LLD 23.6). Codes that expire within minimumUsableDays are never assigned. */
public record CodePool(UUID id, UUID commitmentId, UUID funderOrganisationId, RewardType type, String description,
                       int minimumUsableDays, OffsetDateTime lowSince, OffsetDateTime createdAt) {

    /** The earliest expiry a code may have to be assigned or accepted at the given time. */
    public OffsetDateTime minimumExpiry(OffsetDateTime now) {
        return now.plusDays(minimumUsableDays);
    }
}
