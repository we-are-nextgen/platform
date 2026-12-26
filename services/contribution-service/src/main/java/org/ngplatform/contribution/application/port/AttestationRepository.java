package org.ngplatform.contribution.application.port;

import org.ngplatform.contribution.domain.Attestation;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Attestations (schema contribution). Only the latest attestation of a contribution is active. */
public interface AttestationRepository {

    /** Stores the attestation as the contribution's active one; the earlier one becomes inactive. */
    void add(Attestation attestation);

    Optional<Attestation> findById(UUID id);

    Optional<Attestation> active(UUID contributionId);

    Map<UUID, Attestation> active(Collection<UUID> contributionIds);

    /** ATTEST decisions by the verifier since the time (the quarterly quota). */
    int attestedSince(UUID verifierId, OffsetDateTime since);

    /** ATTEST decisions between two people since the time, in each direction (the reciprocity rule). */
    Reciprocity reciprocity(UUID verifierId, UUID contributorId, OffsetDateTime since);

    /** A cleared RECIPROCITY flag lets the attestation count towards skill levels. */
    void countForSkills(UUID attestationId);

    record Reciprocity(int byVerifier, int byContributor) {

        public int total() {
            return byVerifier + byContributor;
        }

        /** Both have attested the other at least once. */
        public boolean mutual() {
            return byVerifier > 0 && byContributor > 0;
        }
    }
}
