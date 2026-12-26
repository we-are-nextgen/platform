package org.ngplatform.contribution.application;

import org.ngplatform.contribution.domain.Attestation;
import org.ngplatform.contribution.domain.Contribution;
import org.ngplatform.contribution.domain.ContributionVersion;
import org.ngplatform.contribution.domain.Evidence;
import org.ngplatform.contribution.domain.IntegrityFlag;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** What the use cases return to the API layer. */
public final class Views {

    private Views() {
    }

    /** A contribution with its current version and all its evidence. */
    /**
     * A contribution with its current version, all its evidence, the active attestation (or null) and the open
     * integrity flags the caller may see.
     */
    public record ContributionView(Contribution contribution, ContributionVersion current, List<Evidence> evidence,
                                   Attestation attestation, List<IntegrityFlag> openFlags) {

        public ContributionView {
            openFlags = openFlags == null ? List.of() : List.copyOf(openFlags);
        }

        public ContributionView(Contribution contribution, ContributionVersion current, List<Evidence> evidence) {
            this(contribution, current, evidence, null, List.of());
        }
    }

    /** The internal contribution summary: counts of VERIFIED records (stored in Redis, so plain values). */
    public record PersonSummary(UUID personId, int verifiedCount, int level2Count, int level3Count, int projectCount,
                                OffsetDateTime lastVerifiedAt) {
    }

    /** An item of the attestation queue. */
    public record QueueItem(Contribution contribution, ContributionVersion current) {
    }
}
