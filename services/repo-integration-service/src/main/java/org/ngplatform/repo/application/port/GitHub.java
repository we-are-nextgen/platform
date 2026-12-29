package org.ngplatform.repo.application.port;

import org.ngplatform.repo.domain.AccountSignals;
import org.ngplatform.repo.domain.EvidenceReference;
import org.ngplatform.repo.domain.RepositoryInfo;
import org.ngplatform.repo.domain.RepositoryItem;

import java.util.List;
import java.util.Optional;

/**
 * GitHub, as an installation sees it (LLD 23.5). The adapter mints and caches installation tokens and keeps to
 * the rate limits. It throws PROVIDER_RATE_LIMITED (429, with the wait) when GitHub or the installation's request
 * budget says to wait, and PROVIDER_UNAVAILABLE (503) when GitHub cannot be reached.
 */
public interface GitHub {

    /**
     * One page of the repositories the installation can reach, pages counted from 1. Throws INSTALLATION_NOT_FOUND
     * when GitHub no longer knows the installation.
     */
    RepositoryPage installationRepositories(long externalInstallationId, int page, int perPage);

    /** The repository, or empty when the installation cannot reach it (or no longer exists on GitHub). */
    Optional<RepositoryInfo> repository(long externalInstallationId, long externalRepoId);

    /**
     * The item the reference names, or empty when GitHub does not show it to the installation: no such item, an
     * issue number that is a pull request, an empty commit range, or a repository the installation cannot reach.
     */
    Optional<RepositoryItem> item(long externalInstallationId, long externalRepoId, EvidenceReference reference);

    /**
     * The account's public signals, asked through the installation's token; empty when GitHub does not show the
     * account. Throws PROVIDER_UNAVAILABLE when the installation cannot be used.
     */
    Optional<AccountSignals> account(long externalInstallationId, long externalAccountId);

    record RepositoryPage(List<RepositoryInfo> items, boolean more) {
    }
}
