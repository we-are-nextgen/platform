package org.ngplatform.repo.application.events;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.ngplatform.repo.domain.EvidenceFact;
import org.ngplatform.repo.domain.EvidenceKind;
import org.ngplatform.repo.domain.EvidenceState;
import org.ngplatform.repo.domain.Installation;
import org.ngplatform.repo.domain.InstallationStatus;
import org.ngplatform.repo.domain.LinkedRepository;
import org.ngplatform.repo.domain.UnavailableReason;
import org.ngplatform.repo.domain.UnlinkReason;

import java.time.OffsetDateTime;

import java.util.UUID;

/** Event data of contracts/asyncapi.yaml; published through the outbox (LLD 6). Absent values are left out. */
public final class RepoEvents {

    public static final String INSTALLATION_CHANGED = "InstallationChanged";
    public static final String REPOSITORY_LINKED = "RepositoryLinked";
    public static final String REPOSITORY_UNLINKED = "RepositoryUnlinked";
    public static final String EVIDENCE_FETCHED = "RepositoryEvidenceFetched";

    private RepoEvents() {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record InstallationChanged(UUID installationId, long externalInstallationId, String accountLogin,
                                      UUID organisationId, InstallationStatus status) {
        public static InstallationChanged of(Installation i) {
            return new InstallationChanged(i.id(), i.externalInstallationId(), i.accountLogin(), i.organisationId(),
                    i.status());
        }
    }

    public record RepositoryLinked(UUID linkedRepositoryId, UUID projectId, long externalRepoId, String fullName) {
        public static RepositoryLinked of(LinkedRepository r) {
            return new RepositoryLinked(r.id(), r.projectId(), r.externalRepoId(), r.fullName());
        }
    }

    public record RepositoryUnlinked(UUID linkedRepositoryId, UUID projectId, UnlinkReason reason) {
        public static RepositoryUnlinked of(LinkedRepository r, UnlinkReason reason) {
            return new RepositoryUnlinked(r.id(), r.projectId(), reason);
        }
    }

    /** A fact about a repository item; a fetch a contribution asked for carries its contribution and evidence IDs. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record RepositoryEvidenceFetched(UUID contributionId, UUID evidenceId, UUID linkedRepositoryId,
                                            UUID projectId, EvidenceKind kind, String externalId,
                                            Long authorAccountId, String authorLogin, EvidenceState state,
                                            UnavailableReason unavailableReason, String url,
                                            OffsetDateTime fetchedAt) {
        public static RepositoryEvidenceFetched of(UUID contributionId, UUID evidenceId, UUID linkedRepositoryId,
                                                   UUID projectId, EvidenceFact f, OffsetDateTime fetchedAt) {
            return new RepositoryEvidenceFetched(contributionId, evidenceId, linkedRepositoryId, projectId, f.kind(),
                    f.externalId(), f.authorAccountId(), f.authorLogin(), f.state(), f.unavailableReason(), f.url(),
                    fetchedAt);
        }
    }
}
