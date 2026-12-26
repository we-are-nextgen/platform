package org.ngplatform.project.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.SharedErrorCodes;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.platform.rest.ETags;
import org.ngplatform.project.application.Views.ProjectView;
import org.ngplatform.project.application.events.ProjectEvents;
import org.ngplatform.project.application.port.Caller;
import org.ngplatform.project.application.port.IdempotencyStore;
import org.ngplatform.project.application.port.MemberRepository;
import org.ngplatform.project.application.port.MilestoneRepository;
import org.ngplatform.project.application.port.ProjectRepository;
import org.ngplatform.project.application.port.RewardOfferRepository;
import org.ngplatform.project.domain.Project;
import org.ngplatform.project.domain.ProjectDraft;
import org.ngplatform.project.domain.ProjectMember;
import org.ngplatform.project.domain.ProjectRole;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Creating, reading and editing projects (LLD 23.2). */
@ApplicationScoped
public class ProjectService {

    static final String CREATE_OPERATION = "createProject";

    private final ProjectRepository projects;
    private final MilestoneRepository milestones;
    private final RewardOfferRepository offers;
    private final MemberRepository members;
    private final IdempotencyStore idempotency;
    private final ProjectAccess access;
    private final Outbox outbox;
    private final Clock clock;

    @Inject
    public ProjectService(ProjectRepository projects, MilestoneRepository milestones, RewardOfferRepository offers,
                          MemberRepository members, IdempotencyStore idempotency, ProjectAccess access,
                          @PlatformModule("project") Outbox outbox, Clock clock) {
        this.projects = projects;
        this.milestones = milestones;
        this.offers = offers;
        this.members = members;
        this.idempotency = idempotency;
        this.access = access;
        this.outbox = outbox;
        this.clock = clock;
    }

    /**
     * x-protection org-role OWNER or MEMBER of the project's organisation. The caller owns the new DRAFT
     * project and is its first member (ProjectMemberAdded with role OWNER). Vetting is checked at submit (LLD 23.2), so an organisation can prepare
     * projects while it is being vetted.
     */
    @Transactional
    public ProjectView create(Caller caller, UUID idempotencyKey, UUID organisationId, ProjectDraft draft) {
        UUID personId = caller.personId();
        if (!caller.hasOrgRole(organisationId, "OWNER", "MEMBER")) {
            throw Errors.forbidden(SharedErrorCodes.FORBIDDEN, "Organisation role required");
        }
        Optional<UUID> earlier = idempotency.find(idempotencyKey, CREATE_OPERATION, caller.subject());
        if (earlier.isPresent()) {
            return view(access.load(earlier.get()));
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        Project project = Project.create(Ids.newId(), organisationId, personId, draft, now);
        projects.save(project);
        ProjectMember owner = ProjectMember.owner(Ids.newId(), project, now);
        members.save(owner);
        // contribution-service learns project roles only from these events, the owner's included (LLD 23.3)
        outbox.publish(ProjectEvents.MEMBER_ADDED, project.id(), new ProjectEvents.ProjectMemberAdded(project.id(),
                organisationId, owner.personId(), owner.role()));
        idempotency.remember(idempotencyKey, CREATE_OPERATION, caller.subject(), project.id());
        return view(project);
    }

    /** x-protection public; hidden states only for members and staff. */
    @Transactional
    public ProjectView get(UUID projectId, Caller caller) {
        return view(access.visible(projectId, caller));
    }

    /** x-protection project-role OWNER, with If-Match. */
    @Transactional
    public ProjectView update(UUID projectId, Caller caller, String ifMatch, ProjectDraft changes) {
        Project project = access.withRole(projectId, caller, ProjectRole.OWNER);
        ETags.requireMatch(ifMatch, project.version());
        project.update(changes, members.countActive(projectId));
        project.touch(OffsetDateTime.now(clock));
        projects.save(project);
        return view(project);
    }

    ProjectView view(Project project) {
        return new ProjectView(project, milestones.listByProject(project.id()), offers.listByProject(project.id()),
                members.countActive(project.id()));
    }
}
