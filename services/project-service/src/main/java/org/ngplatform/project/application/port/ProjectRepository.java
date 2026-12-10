package org.ngplatform.project.application.port;

import org.ngplatform.project.domain.Project;
import org.ngplatform.project.domain.ProjectStatus;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface ProjectRepository {

    Optional<Project> findById(UUID id);

    /** Saves and sets the new version; PRECONDITION_FAILED when the row changed meanwhile. */
    void save(Project project);

    /** Public search: statuses given, optional text, domain and any of the skills, by ID after the cursor. */
    List<Project> search(String text, UUID domainId, List<UUID> skillIds, Set<ProjectStatus> statuses, UUID after, int max);

    /** Projects the person is an active member of (owner included). */
    List<Project> listForMember(UUID personId, ProjectStatus status, UUID after, int max);

    /** Projects in the given states whose last activity is at or before the cut-off (inactivity job). */
    List<Project> listQuietSince(Set<ProjectStatus> statuses, OffsetDateTime cutOff, int max);
}
