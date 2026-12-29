package org.ngplatform.repo.application.port;

import org.ngplatform.repo.domain.Installation;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface InstallationRepository {

    Optional<Installation> findById(UUID id);

    /** Locks the row for the rest of the transaction, so concurrent webhooks for one installation apply in turn. */
    Optional<Installation> findByExternalIdForUpdate(long externalInstallationId);

    /**
     * An ACTIVE installation to read public GitHub data through: one the account installed itself if there is one,
     * else the most recently changed.
     */
    Optional<Installation> activeFor(long preferredInstallerAccountId);

    void insert(Installation installation);

    void update(Installation installation);

    /** Installations claimed by the organisation, REMOVED ones left out, in ID order after {@code after}. */
    List<Installation> claimedBy(UUID organisationId, UUID after, int limit);

    /** Active, unclaimed installations made by one of the accounts, in ID order after {@code after}. */
    List<Installation> unclaimedInstalledBy(Set<Long> accountIds, UUID after, int limit);
}
