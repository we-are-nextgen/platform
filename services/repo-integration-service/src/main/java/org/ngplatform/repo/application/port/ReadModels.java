package org.ngplatform.repo.application.port;

import org.ngplatform.repo.domain.ProjectRole;
import org.ngplatform.repo.domain.ProjectState;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Copies of other services' data, kept from their events (LLD 6). Every write is safe to repeat. */
public interface ReadModels {

    void organisationStatus(UUID organisationId, String status);

    Optional<String> organisationStatus(UUID organisationId);

    /** Keeps the newest state: an older event that arrives late changes nothing. */
    void projectState(UUID projectId, UUID organisationId, ProjectState state, OffsetDateTime changedAt);

    void memberAdded(UUID projectId, UUID organisationId, UUID personId, ProjectRole role);

    void memberRemoved(UUID projectId, UUID personId);

    Optional<ProjectRole> projectRole(UUID projectId, UUID personId);

    /** The project's organisation, from its state or member events. */
    Optional<UUID> projectOrganisation(UUID projectId);
}
