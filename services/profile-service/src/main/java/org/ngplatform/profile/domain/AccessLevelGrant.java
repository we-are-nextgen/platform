package org.ngplatform.profile.domain;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Append-only record of an access level given to an organisation by hand (D17). */
public record AccessLevelGrant(UUID id, UUID organisationId, AccessLevel level, String source, UUID grantedBy,
                               String reason, OffsetDateTime validFrom, OffsetDateTime validUntil) {

    public static final String MANUAL = "MANUAL";

    public boolean validAt(OffsetDateTime when) {
        return !validFrom.isAfter(when) && (validUntil == null || validUntil.isAfter(when));
    }

    /** The latest valid grant counts; without one the organisation is on BASE. */
    public static AccessLevel current(List<AccessLevelGrant> grants, OffsetDateTime now) {
        return grants.stream()
                .filter(g -> g.validAt(now))
                .max(Comparator.comparing(AccessLevelGrant::validFrom))
                .map(AccessLevelGrant::level)
                .orElse(AccessLevel.BASE);
    }
}
