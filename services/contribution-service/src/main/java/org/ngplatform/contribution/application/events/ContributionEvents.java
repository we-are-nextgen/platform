package org.ngplatform.contribution.application.events;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.ngplatform.contribution.domain.ContributionStatus;
import org.ngplatform.contribution.domain.ContributionType;
import org.ngplatform.contribution.domain.DisputeStatus;
import org.ngplatform.contribution.domain.Evidence;
import org.ngplatform.contribution.domain.EvidenceKind;
import org.ngplatform.contribution.domain.IntegrityFlagKind;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Event data of contracts/asyncapi.yaml; published through the outbox (LLD 6). Absent values are left out. */
public final class ContributionEvents {

    public static final String SUBMITTED = "ContributionSubmitted";
    public static final String EVIDENCE_ADDED = "ContributionEvidenceAdded";
    public static final String WITHDRAWN = "ContributionWithdrawn";
    public static final String MACHINE_VERIFIED = "ContributionMachineVerified";
    public static final String INTEGRITY_FLAG_RAISED = "IntegrityFlagRaised";
    public static final String INTEGRITY_FLAG_CLEARED = "IntegrityFlagCleared";
    public static final String ATTESTED = "ContributionAttested";
    public static final String REJECTED = "ContributionRejected";
    public static final String DISPUTED = "ContributionDisputed";
    public static final String DISPUTE_RESOLVED = "ContributionDisputeResolved";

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

    public record IntegrityFlagCleared(UUID flagId, UUID contributionId, UUID contributorId) {
    }

    /**
     * countsForSkills is false while the attestation is under review (RECIPROCITY); IntegrityFlagCleared lets it
     * count. milestoneId is left out when the contribution has none.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ContributionAttested(UUID contributionId, UUID contributorId, UUID projectId, UUID milestoneId,
                                       UUID verifierId, ContributionType type, int level, List<UUID> confirmedSkillIds,
                                       boolean hasOutcome, boolean countsForSkills, OffsetDateTime attestedAt) {
    }

    /** reason is the verifier's comment, cut to 200 characters. */
    public record ContributionRejected(UUID contributionId, UUID contributorId, UUID projectId, UUID verifierId,
                                       String reason) {
    }

    public record ContributionDisputed(UUID contributionId, UUID contributorId, UUID projectId, UUID disputeId,
                                       UUID raisedBy) {
    }

    /** outcome UPHELD or DISMISSED; status is the contribution's status afterwards. */
    public record ContributionDisputeResolved(UUID contributionId, UUID contributorId, UUID disputeId,
                                              DisputeStatus outcome, ContributionStatus status) {
    }
}
