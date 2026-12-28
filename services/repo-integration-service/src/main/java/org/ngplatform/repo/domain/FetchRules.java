package org.ngplatform.repo.domain;

import java.util.Optional;
import java.util.UUID;

/**
 * Whether an item may be read from GitHub at all, before any request is made (LLD 23.5, decisions of 2026-12-27).
 * Evidence counts only from a repository LINKED to the contribution's own project, through an ACTIVE installation.
 */
public final class FetchRules {

    private FetchRules() {
    }

    /**
     * The reason the item cannot be read, or empty when it may be read.
     *
     * @param repository      the linked repository the evidence names, or null when the ID names none
     * @param expectedProject the contribution's project when known, else null
     * @param installation    the status of the repository's installation, or null when the repository is unknown
     * @param reference       the parsed reference, empty when it does not have the form of its kind
     */
    public static Optional<UnavailableReason> blocked(LinkedRepository repository, UUID expectedProject,
                                                      InstallationStatus installation,
                                                      Optional<EvidenceReference> reference) {
        if (repository == null || repository.status() == LinkStatus.UNLINKED
                || expectedProject != null && !expectedProject.equals(repository.projectId())) {
            return Optional.of(UnavailableReason.NOT_LINKED);
        }
        if (reference.isEmpty()) {
            return Optional.of(UnavailableReason.INVALID_REFERENCE);
        }
        if (repository.status() == LinkStatus.ACCESS_LOST || installation != InstallationStatus.ACTIVE) {
            return Optional.of(UnavailableReason.ACCESS_LOST);
        }
        return Optional.empty();
    }
}
