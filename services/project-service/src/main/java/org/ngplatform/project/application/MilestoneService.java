package org.ngplatform.project.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.project.application.events.ProjectEvents;
import org.ngplatform.project.application.port.Caller;
import org.ngplatform.project.application.port.MilestoneRepository;
import org.ngplatform.project.application.port.ProjectRepository;
import org.ngplatform.project.domain.Milestone;
import org.ngplatform.project.domain.MilestoneStatus;
import org.ngplatform.project.domain.Project;
import org.ngplatform.project.domain.ProjectErrors;
import org.ngplatform.project.domain.ProjectRole;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Milestones: planned by the owner, signed off while the project is IN_PROGRESS (LLD 23.2). */
@ApplicationScoped
public class MilestoneService {

    private final MilestoneRepository milestones;
    private final ProjectRepository projects;
    private final ProjectAccess access;
    private final Outbox outbox;
    private final Clock clock;

    @Inject
    public MilestoneService(MilestoneRepository milestones, ProjectRepository projects, ProjectAccess access,
                            @PlatformModule("project") Outbox outbox, Clock clock) {
        this.milestones = milestones;
        this.projects = projects;
        this.access = access;
        this.outbox = outbox;
        this.clock = clock;
    }

    @Transactional
    public Milestone create(UUID projectId, Caller caller, String title, String description, LocalDate dueOn,
                            Integer weight, Integer position) {
        Project project = access.withRole(projectId, caller, ProjectRole.OWNER);
        project.requireMilestonesEditable();
        int next = position != null ? position : milestones.listByProject(projectId).stream()
                .mapToInt(Milestone::position).max().orElse(0) + 1;
        Milestone m = Milestone.plan(Ids.newId(), projectId, next, title, description, dueOn, weight);
        milestones.save(m);
        touch(project);
        return m;
    }

    @Transactional
    public Milestone update(UUID projectId, UUID milestoneId, Caller caller, String title, String description,
                            LocalDate dueOn, Integer weight, Integer position, MilestoneStatus status) {
        Project project = access.withRole(projectId, caller, ProjectRole.OWNER);
        project.requireMilestonesEditable();
        Milestone m = find(projectId, milestoneId);
        m.update(title, description, dueOn, weight, position, status);
        milestones.save(m);
        touch(project);
        return m;
    }

    @Transactional
    public Milestone signOff(UUID projectId, UUID milestoneId, Caller caller) {
        Project project = access.withRole(projectId, caller, ProjectRole.OWNER);
        project.requireInProgress("sign off a milestone of");
        Milestone m = find(projectId, milestoneId);
        OffsetDateTime now = OffsetDateTime.now(clock);
        m.signOff(caller.personId(), now);
        milestones.save(m);
        touch(project);
        outbox.publish(ProjectEvents.MILESTONE_SIGNED_OFF, projectId,
                new ProjectEvents.ProjectMilestoneSignedOff(projectId, milestoneId, m.signedOffBy(), now));
        return m;
    }

    private Milestone find(UUID projectId, UUID milestoneId) {
        return milestones.find(projectId, milestoneId).orElseThrow(() ->
                Errors.notFound(ProjectErrors.MILESTONE_NOT_FOUND, "No milestone " + milestoneId));
    }

    private void touch(Project project) {
        project.touch(OffsetDateTime.now(clock));
        projects.save(project);
    }
}
