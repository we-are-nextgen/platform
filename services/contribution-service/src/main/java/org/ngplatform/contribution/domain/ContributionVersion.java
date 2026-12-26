package org.ngplatform.contribution.domain;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** One version of a contribution; immutable once written (LLD 23.3). */
public record ContributionVersion(UUID contributionId, int number, String title, String scope, String outcome,
                                  LocalDate startedOn, LocalDate endedOn, List<UUID> skillIds, UUID createdBy,
                                  OffsetDateTime createdAt) {

    public ContributionVersion {
        Objects.requireNonNull(contributionId);
        Objects.requireNonNull(createdBy);
        skillIds = List.copyOf(skillIds);
    }

    public static ContributionVersion of(UUID contributionId, int number, VersionDraft d, UUID createdBy,
                                         OffsetDateTime now) {
        return new ContributionVersion(contributionId, number, d.title(), d.scope(), d.outcome(), d.startedOn(),
                d.endedOn(), d.skillIds(), createdBy, now);
    }
}
