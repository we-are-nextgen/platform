package org.ngplatform.project.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.project.application.events.ProjectEvents;
import org.ngplatform.project.application.port.Caller;
import org.ngplatform.project.application.port.Cursors;
import org.ngplatform.project.application.port.MemberRepository;
import org.ngplatform.project.application.port.Page;
import org.ngplatform.project.application.port.ProjectRepository;
import org.ngplatform.project.domain.Project;
import org.ngplatform.project.domain.ProjectErrors;
import org.ngplatform.project.domain.ProjectMember;
import org.ngplatform.project.domain.ProjectRole;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

/** The project team: members list it, the owner removes members (LLD 23.2). */
@ApplicationScoped
public class MemberService {

    private final MemberRepository members;
    private final ProjectRepository projects;
    private final ProjectAccess access;
    private final Outbox outbox;
    private final Clock clock;

    @Inject
    public MemberService(MemberRepository members, ProjectRepository projects, ProjectAccess access,
                         @PlatformModule("project") Outbox outbox,
                         Clock clock) {
        this.members = members;
        this.projects = projects;
        this.access = access;
        this.outbox = outbox;
        this.clock = clock;
    }

    @Transactional
    public Page<ProjectMember> list(UUID projectId, Caller caller, String cursor, Integer limit) {
        access.withRole(projectId, caller, ProjectRole.OWNER, ProjectRole.MAINTAINER, ProjectRole.MEMBER);
        int max = Cursors.limit(limit);
        return Cursors.page(members.list(projectId, Cursors.decode(cursor), max + 1), max, ProjectMember::id);
    }

    @Transactional
    public void remove(UUID projectId, UUID personId, Caller caller) {
        Project project = access.withRole(projectId, caller, ProjectRole.OWNER);
        ProjectMember member = members.findActive(projectId, personId).orElseThrow(() ->
                Errors.notFound(ProjectErrors.MEMBER_NOT_FOUND, "The person is not a member of the project"));
        OffsetDateTime now = OffsetDateTime.now(clock);
        member.remove(now);
        members.save(member);
        project.touch(now);
        projects.save(project);
        outbox.publish(ProjectEvents.MEMBER_REMOVED, projectId,
                new ProjectEvents.ProjectMemberRemoved(projectId, personId, "Removed by the owner"));
    }
}
