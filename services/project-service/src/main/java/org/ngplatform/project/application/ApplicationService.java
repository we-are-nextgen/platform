package org.ngplatform.project.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.project.application.events.ProjectEvents;
import org.ngplatform.project.application.port.ApplicationRepository;
import org.ngplatform.project.application.port.Caller;
import org.ngplatform.project.application.port.Cursors;
import org.ngplatform.project.application.port.IdempotencyStore;
import org.ngplatform.project.application.port.MemberRepository;
import org.ngplatform.project.application.port.Page;
import org.ngplatform.project.application.port.ProjectRepository;
import org.ngplatform.project.domain.Application;
import org.ngplatform.project.domain.ApplicationStatus;
import org.ngplatform.project.domain.Project;
import org.ngplatform.project.domain.ProjectErrors;
import org.ngplatform.project.domain.ProjectMember;
import org.ngplatform.project.domain.ProjectRole;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Applications and the team they build (LLD 16 flow 2, 23.2). */
@ApplicationScoped
public class ApplicationService {

    static final String APPLY_OPERATION = "applyToProject";

    private final ApplicationRepository applications;
    private final MemberRepository members;
    private final ProjectRepository projects;
    private final ProjectAccess access;
    private final IdempotencyStore idempotency;
    private final Outbox outbox;
    private final Clock clock;

    @Inject
    public ApplicationService(ApplicationRepository applications, MemberRepository members,
                              ProjectRepository projects, ProjectAccess access,
                              IdempotencyStore idempotency, @PlatformModule("project") Outbox outbox,
                              Clock clock) {
        this.applications = applications;
        this.members = members;
        this.projects = projects;
        this.access = access;
        this.idempotency = idempotency;
        this.outbox = outbox;
        this.clock = clock;
    }

    /** x-protection contributor: the project must be visible, recruiting and below capacity. */
    @Transactional
    public Application apply(UUID projectId, Caller caller, UUID idempotencyKey, String motivation,
                             List<UUID> skillIds) {
        UUID personId = caller.personId();
        Project project = access.visible(projectId, caller);
        var earlier = idempotency.find(idempotencyKey, APPLY_OPERATION, caller.subject());
        if (earlier.isPresent()) {
            return find(projectId, earlier.get());
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        Application application = Application.submit(Ids.newId(), project, personId, motivation, skillIds,
                members.countActive(projectId), members.findActive(projectId, personId).isPresent(),
                applications.hasOpen(projectId, personId), now);
        applications.save(application);
        idempotency.remember(idempotencyKey, APPLY_OPERATION, caller.subject(), application.id());
        outbox.publish(ProjectEvents.APPLICATION_SUBMITTED, application.id(), new ProjectEvents.ApplicationSubmitted(
                application.id(), projectId, personId, project.ownerId()));
        return application;
    }

    @Transactional
    public Page<Application> list(UUID projectId, Caller caller, ApplicationStatus status, String cursor,
                                  Integer limit) {
        access.withRole(projectId, caller, ProjectRole.OWNER);
        int max = Cursors.limit(limit);
        return Cursors.page(applications.listByProject(projectId, status, Cursors.decode(cursor), max + 1), max,
                Application::id);
    }

    @Transactional
    public Page<Application> listMine(Caller caller, ApplicationStatus status, String cursor, Integer limit) {
        int max = Cursors.limit(limit);
        return Cursors.page(applications.listByPerson(caller.personId(), status, Cursors.decode(cursor), max + 1),
                max, Application::id);
    }

    /** Accept: capacity checked again; the applicant joins as MEMBER (ProjectMemberAdded). */
    @Transactional
    public Application accept(UUID projectId, UUID applicationId, Caller caller, String reason) {
        Project project = access.withRole(projectId, caller, ProjectRole.OWNER);
        Application application = find(projectId, applicationId);
        OffsetDateTime now = OffsetDateTime.now(clock);
        application.accept(caller.personId(), reason, project, members.countActive(projectId), now);
        applications.save(application);
        ProjectMember member = ProjectMember.join(Ids.newId(), projectId, application.personId(), now);
        members.save(member);
        project.touch(now);
        projects.save(project);
        outbox.publish(ProjectEvents.APPLICATION_DECIDED, applicationId, new ProjectEvents.ApplicationDecided(
                applicationId, projectId, application.personId(), ApplicationStatus.ACCEPTED.name()));
        outbox.publish(ProjectEvents.MEMBER_ADDED, projectId, new ProjectEvents.ProjectMemberAdded(projectId,
                project.organisationId(), member.personId(), member.role()));
        return application;
    }

    @Transactional
    public Application decline(UUID projectId, UUID applicationId, Caller caller, String reason) {
        access.withRole(projectId, caller, ProjectRole.OWNER);
        Application application = find(projectId, applicationId);
        application.decline(caller.personId(), reason, OffsetDateTime.now(clock));
        applications.save(application);
        outbox.publish(ProjectEvents.APPLICATION_DECIDED, applicationId, new ProjectEvents.ApplicationDecided(
                applicationId, projectId, application.personId(), ApplicationStatus.DECLINED.name()));
        return application;
    }

    /** x-protection contributor with ownership: only the applicant withdraws. Not found for anyone else. */
    @Transactional
    public Application withdraw(UUID projectId, UUID applicationId, Caller caller) {
        UUID personId = caller.personId();
        Application application = find(projectId, applicationId);
        if (!application.personId().equals(personId)) {
            throw Errors.notFound(ProjectErrors.APPLICATION_NOT_FOUND, "No application " + applicationId);
        }
        application.withdraw(OffsetDateTime.now(clock));
        applications.save(application);
        return application;
    }

    private Application find(UUID projectId, UUID applicationId) {
        return applications.find(projectId, applicationId).orElseThrow(() ->
                Errors.notFound(ProjectErrors.APPLICATION_NOT_FOUND, "No application " + applicationId));
    }
}
