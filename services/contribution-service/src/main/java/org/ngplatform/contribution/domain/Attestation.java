package org.ngplatform.contribution.domain;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * A verifier's decision on one version of a contribution (LLD 23.3). Only the latest attestation of a contribution
 * is active. The eligibility snapshot records why the verifier was allowed, for later audits; it holds no person
 * IDs, so erasure only has to replace the verifier ID. countsForSkills is false while a RECIPROCITY flag is open.
 */
public record Attestation(UUID id, UUID contributionId, int versionNumber, UUID verifierId,
                          AttestationDecision decision, List<UUID> confirmedSkillIds, Integer levelGranted,
                          String comment, VerifierBasis basis, Map<String, Object> eligibilitySnapshot,
                          boolean countsForSkills, OffsetDateTime createdAt) {

    public Attestation {
        Objects.requireNonNull(id);
        Objects.requireNonNull(contributionId);
        Objects.requireNonNull(verifierId);
        Objects.requireNonNull(decision);
        Objects.requireNonNull(basis);
        confirmedSkillIds = confirmedSkillIds == null ? List.of() : List.copyOf(confirmedSkillIds);
        eligibilitySnapshot = eligibilitySnapshot == null ? Map.of() : Map.copyOf(eligibilitySnapshot);
    }
}
