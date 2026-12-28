package org.ngplatform.repo.application.port;

import org.ngplatform.repo.domain.LinkedRepository;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** linked_repository (LLD 23.5). The *ForUpdate methods lock the rows they return. */
public interface LinkedRepositories {

    Optional<LinkedRepository> findById(UUID id);

    Optional<LinkedRepository> findForUpdate(UUID installationId, long externalRepoId);

    /** The row that links this GitHub repository now, from any installation. */
    Optional<LinkedRepository> findLinkedForUpdate(long externalRepoId);

    /** The row that links this GitHub repository now, without a lock. */
    Optional<LinkedRepository> findLinked(long externalRepoId);

    void insert(LinkedRepository repository);

    void update(LinkedRepository repository);

    /** The project's LINKED and ACCESS_LOST repositories, in ID order after {@code after}. */
    List<LinkedRepository> forProject(UUID projectId, UUID after, int limit);

    /** Which project each of these repositories is linked to now. */
    Map<Long, UUID> linkedProjects(Collection<Long> externalRepoIds);

    /** LINKED rows of the installation, all of them or only these repositories. */
    List<LinkedRepository> linkedForInstallationForUpdate(UUID installationId, Collection<Long> externalRepoIds);

    /** LINKED rows whose project was COMPLETED or ABANDONED before the time. */
    List<UUID> linkedInProjectsClosedBefore(OffsetDateTime before, int limit);
}
