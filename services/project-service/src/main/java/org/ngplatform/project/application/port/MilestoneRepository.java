package org.ngplatform.project.application.port;

import org.ngplatform.project.domain.Milestone;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MilestoneRepository {

    Optional<Milestone> find(UUID projectId, UUID milestoneId);

    /** Ordered by position, then creation. */
    List<Milestone> listByProject(UUID projectId);

    void save(Milestone milestone);
}
