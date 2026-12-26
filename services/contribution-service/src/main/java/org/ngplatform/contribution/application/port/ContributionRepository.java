package org.ngplatform.contribution.application.port;

import org.ngplatform.contribution.application.Views;
import org.ngplatform.contribution.domain.Contribution;
import org.ngplatform.contribution.domain.ContributionStatus;
import org.ngplatform.contribution.domain.ContributionVersion;
import org.ngplatform.contribution.domain.Evidence;
import org.ngplatform.contribution.domain.Visibility;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Contributions with their versions and evidence (schema contribution). */
public interface ContributionRepository {

    Optional<Contribution> findById(UUID id);

    /** Saves the aggregate; PRECONDITION_FAILED when it changed meanwhile (optimistic locking). */
    void save(Contribution contribution);

    void addVersion(ContributionVersion version);

    void addEvidence(Evidence evidence);

    Optional<ContributionVersion> findVersion(UUID contributionId, int number);

    /** The current version of each contribution, for lists. */
    Map<UUID, ContributionVersion> currentVersions(Collection<Contribution> contributions);

    List<Evidence> evidence(UUID contributionId);

    Map<UUID, List<Evidence>> evidence(Collection<UUID> contributionIds);

    Optional<Evidence> findEvidence(UUID evidenceId);

    /** Evidence naming the item in the linked repository (facts from webhooks carry no evidence ID). */
    List<Evidence> evidenceFor(UUID repositoryId, String externalRef);

    /** Stores what was fetched: matched account, machine-verified, fetched at. */
    void updateEvidence(Evidence evidence);

    /**
     * PersonErased: the person's records stay, under the pseudonym and without what the person wrote; so do their
     * attestations, disputes and flag decisions as verifier, raiser or moderator.
     */
    void anonymise(UUID personId, UUID pseudonym);

    /** Submissions by the contributor since the time, oldest first (the daily rate limit). */
    List<OffsetDateTime> submittedSince(UUID contributorId, OffsetDateTime since);

    /** The contributor's own records, ordered by ID. */
    List<Contribution> listByContributor(UUID contributorId, ContributionStatus status, UUID projectId, UUID after,
                                         int max);

    /**
     * A project's records, ordered by ID. With viewer set, PRIVATE records of other contributors are left out
     * (plain project members); without, everything (verifiers).
     */
    List<Contribution> listByProject(UUID projectId, ContributionStatus status, UUID viewer, UUID after, int max);

    /**
     * The attestation queue: SUBMITTED records of projects the person owns or maintains, other than the person's
     * own, ordered by ID.
     */
    List<Contribution> awaitingDecision(UUID verifierId, UUID after, int max);

    /** Counts of the person's VERIFIED records, for the internal summary. */
    Views.PersonSummary summary(UUID personId);

    /** A person's records in the status with one of the visibilities, ordered by ID. */
    List<Contribution> listVisible(UUID contributorId, ContributionStatus status, Set<Visibility> visibilities,
                                   UUID after, int max);
}
