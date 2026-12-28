package org.ngplatform.repo.application.port;

import org.ngplatform.repo.domain.EvidenceFact;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** evidence_record (LLD 23.5): the last fact read for each item of a linked repository. */
public interface EvidenceRecords {

    /** The content hash of the item's last fact. */
    Optional<String> contentHash(UUID linkedRepositoryId, EvidenceFact fact);

    /** Keeps the fact as the item's last one. Only facts that were read are kept, never UNAVAILABLE ones. */
    void save(UUID linkedRepositoryId, EvidenceFact fact, OffsetDateTime fetchedAt);
}
