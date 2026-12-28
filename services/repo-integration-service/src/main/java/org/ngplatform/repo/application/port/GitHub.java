package org.ngplatform.repo.application.port;

import org.ngplatform.repo.domain.RepositoryInfo;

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

    record RepositoryPage(List<RepositoryInfo> items, boolean more) {
    }
}
