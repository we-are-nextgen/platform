package org.ngplatform.repo.application.port;

import org.ngplatform.repo.domain.EvidenceKind;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * evidence_fetch: the items waiting to be read from GitHub. A request for an evidence item that is waiting already
 * replaces it, and so does a webhook for the same repository item; each replacement raises the version, so a fetch
 * that was running meanwhile does not mark the newer request done.
 */
public interface EvidenceFetches {

    /**
     * One item to read. A requested fetch names the contribution and the evidence item; a webhook fetch names
     * neither and carries the linked repository's project.
     */
    record Job(UUID id, UUID contributionId, UUID evidenceId, UUID projectId, UUID linkedRepositoryId,
               EvidenceKind kind, String externalRef, int attempts, int version) {

        public boolean requested() {
            return evidenceId != null;
        }
    }

    /** Adds the job, or replaces the waiting one for the same evidence item (or webhook item). */
    void request(Job job, OffsetDateTime now);

    /** IDs of PENDING jobs that are due, oldest first. */
    List<UUID> due(OffsetDateTime now, int limit);

    /**
     * Takes a due job for this process until {@code leaseUntil}, so another replica skips it while GitHub is asked;
     * empty when it is not due any more or another process holds it.
     */
    Optional<Job> claim(UUID id, OffsetDateTime now, OffsetDateTime leaseUntil);

    /** Marks the job DONE, unless it was requested again since {@code version} was claimed. */
    void done(UUID id, int version, OffsetDateTime now);

    /** Leaves the job PENDING until {@code at}, with the attempts counted so far. */
    void retryAt(UUID id, int version, int attempts, String error, OffsetDateTime at);

    /** Gives up on the job. */
    void failed(UUID id, int version, int attempts, String error, OffsetDateTime now);

    /** The project of an earlier fetch for the contribution, as its contribution events named it. */
    Optional<UUID> projectOfContribution(UUID contributionId);

    /** Deletes DONE and FAILED jobs last changed before the time; returns how many. */
    int deleteFinishedBefore(OffsetDateTime before);
}
