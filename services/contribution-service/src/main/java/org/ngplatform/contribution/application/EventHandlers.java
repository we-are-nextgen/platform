package org.ngplatform.contribution.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.contribution.application.port.ProjectDirectory;
import org.ngplatform.contribution.domain.ProjectMembership;
import org.ngplatform.contribution.domain.ProjectRole;
import org.ngplatform.contribution.domain.ProjectSnapshot;
import org.ngplatform.contribution.domain.ProjectState;

import java.util.UUID;

/**
 * Keeps the project read model from project-service's events (LLD 23.3). Called inside the inbox's
 * transaction, once per event.
 */
@ApplicationScoped
public class EventHandlers {

    private final ProjectDirectory projects;

    @Inject
    public EventHandlers(ProjectDirectory projects) {
        this.projects = projects;
    }

    /** ProjectStateChanged: the project's current state and organisation. */
    public void projectStateChanged(UUID projectId, UUID organisationId, ProjectState to) {
        projects.saveProject(new ProjectSnapshot(projectId, organisationId, to));
    }

    /** ProjectMemberAdded: the owner at creation, others when their application is accepted. */
    public void memberAdded(UUID projectId, UUID personId, ProjectRole role) {
        projects.saveMembership(new ProjectMembership(projectId, personId, role, true));
    }

    /** ProjectMemberRemoved: the person keeps the role on record, inactive (history for attestations). */
    public void memberRemoved(UUID projectId, UUID personId) {
        projects.membership(projectId, personId).ifPresent(m ->
                projects.saveMembership(new ProjectMembership(projectId, personId, m.role(), false)));
    }
}
