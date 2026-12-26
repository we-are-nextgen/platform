package org.ngplatform.contribution.application.port;

import org.ngplatform.contribution.domain.ProjectMembership;
import org.ngplatform.contribution.domain.ProjectSnapshot;

import java.util.Optional;
import java.util.UUID;

/** The read model of projects and their teams, filled from project-service's events (LLD 23.3). */
public interface ProjectDirectory {

    Optional<ProjectSnapshot> project(UUID projectId);

    void saveProject(ProjectSnapshot project);

    /** The person's membership, current or former. */
    Optional<ProjectMembership> membership(UUID projectId, UUID personId);

    void saveMembership(ProjectMembership membership);

    /** Active members of the project, of any role. */
    int activeMembers(UUID projectId);
}
