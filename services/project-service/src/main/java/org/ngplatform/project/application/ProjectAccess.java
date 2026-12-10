package org.ngplatform.project.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.SharedErrorCodes;
import org.ngplatform.project.application.port.Caller;
import org.ngplatform.project.application.port.MemberRepository;
import org.ngplatform.project.application.port.ProjectRepository;
import org.ngplatform.project.domain.Project;
import org.ngplatform.project.domain.ProjectErrors;
import org.ngplatform.project.domain.ProjectMember;
import org.ngplatform.project.domain.ProjectRole;

import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

/**
 * Loading projects and the project-role checks (x-protection level project-role, LLD 5). A project the caller may
 * not see is reported as not found, so its existence is not revealed.
 */
@ApplicationScoped
public class ProjectAccess {

    private final ProjectRepository projects;
    private final MemberRepository members;

    @Inject
    public ProjectAccess(ProjectRepository projects, MemberRepository members) {
        this.projects = projects;
        this.members = members;
    }

    /** Public when OPEN or later; members and staff always. */
    public Project visible(UUID projectId, Caller caller) {
        Project project = load(projectId);
        if (project.isPublic() || (caller != null && (caller.isStaff() || isMember(project, caller)))) {
            return project;
        }
        throw notFound(projectId);
    }

    /** The project, for a caller holding one of the project roles; staff get no project roles. */
    public Project withRole(UUID projectId, Caller caller, ProjectRole... roles) {
        Project project = load(projectId);
        Optional<ProjectMember> member = Optional.ofNullable(caller.personIdOrNull())
                .flatMap(p -> members.findActive(projectId, p));
        if (member.isEmpty()) {
            if (project.isPublic()) {
                throw Errors.forbidden(SharedErrorCodes.FORBIDDEN, "Project role required");
            }
            throw notFound(projectId);
        }
        if (!Arrays.asList(roles).contains(member.get().role())) {
            throw Errors.forbidden(SharedErrorCodes.FORBIDDEN, "Project role required");
        }
        return project;
    }

    /** For staff actions (moderators): any state. */
    public Project load(UUID projectId) {
        return projects.findById(projectId).orElseThrow(() -> notFound(projectId));
    }

    public boolean isMember(Project project, Caller caller) {
        UUID personId = caller.personIdOrNull();
        return personId != null && members.findActive(project.id(), personId).isPresent();
    }

    private static RuntimeException notFound(UUID projectId) {
        return Errors.notFound(ProjectErrors.PROJECT_NOT_FOUND, "No project " + projectId);
    }
}
