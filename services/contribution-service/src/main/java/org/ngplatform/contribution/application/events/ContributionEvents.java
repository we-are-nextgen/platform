package org.ngplatform.contribution.application.events;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.ngplatform.contribution.domain.ContributionType;
import org.ngplatform.contribution.domain.Evidence;
import org.ngplatform.contribution.domain.EvidenceKind;
import org.ngplatform.contribution.domain.IntegrityFlagKind;

import java.util.List;
import java.util.UUID;

/** Event data of contracts/asyncapi.yaml; published through the outbox (LLD 6). Absent values are left out. */
public final class ContributionEvents {

    public static final String SUBMITTED = "ContributionSubmitted";
    public static final String EVIDENCE_ADDED = "ContributionEvidenceAdded";
    public static final String WITHDRAWN = "ContributionWithdrawn";
    public static final String MACHINE_VERIFIED = "ContributionMachineVerified";
    public static final String INTEGRITY_FLAG_RAISED = "IntegrityFlagRaised";

    private ContributionEvents() {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record EvidenceRef(UUID evidenceId, EvidenceKind kind, String externalRef, UUID repositoryId) {

        public static EvidenceRef of(Evidence e) {
            return new EvidenceRef(e.id(), e.kind(), e.externalRef(), e.repositoryId());
        }

        public static List<EvidenceRef> of(List<Evidence> items) {
            return items.stream().map(EvidenceRef::of).toList();
        }
    }

    /** On creation and again for each new version, with that version's number and all evidence so far. */
    public record ContributionSubmitted(UUID contributionId, UUID contributorId, UUID projectId,
                                        ContributionType type, int versionNumber, List<UUID> skillIds,
                                        List<EvidenceRef> evidence) {
    }

    /** Evidence added to the current version: only the new items. */
    public record ContributionEvidenceAdded(UUID contributionId, UUID contributorId, UUID projectId,
                                            int versionNumber, List<EvidenceRef> evidence) {
    }

    public record ContributionWithdrawn(UUID contributionId, UUID contributorId, UUID projectId) {
    }

    public record ContributionMachineVerified(UUID contributionId, UUID contributorId, UUID projectId) {
    }

    /** verifierId is left out for flags that concern no attestation, such as ACCOUNT_MISMATCH. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record IntegrityFlagRaised(UUID flagId, UUID contributionId, UUID contributorId, IntegrityFlagKind kind,
                                      UUID verifierId) {
    }
}
