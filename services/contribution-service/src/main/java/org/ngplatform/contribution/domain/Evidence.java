package org.ngplatform.contribution.domain;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * An evidence item, added to one version. Repository items start unverified; repo-integration-service's
 * RepositoryEvidenceFetched fills matchedAccount, machineVerified and fetchedAt (LLD 23.3).
 */
public record Evidence(UUID id, UUID contributionId, int versionNumber, EvidenceKind kind, String externalRef,
                       String url, UUID repositoryId, String matchedAccount, boolean machineVerified,
                       OffsetDateTime fetchedAt) {

    public Evidence {
        Objects.requireNonNull(id);
        Objects.requireNonNull(contributionId);
        Objects.requireNonNull(kind);
    }

    public static Evidence added(UUID id, UUID contributionId, int versionNumber, EvidenceDraft d) {
        return new Evidence(id, contributionId, versionNumber, d.kind(), d.externalRef(), d.url(), d.repositoryId(),
                null, false, null);
    }
}
