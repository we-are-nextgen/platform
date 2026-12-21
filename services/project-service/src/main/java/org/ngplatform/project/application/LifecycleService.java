package org.ngplatform.project.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.project.application.Views.ProjectView;
import org.ngplatform.project.application.events.ProjectEvents;
import org.ngplatform.project.application.port.Caller;
import org.ngplatform.project.application.port.MemberRepository;
import org.ngplatform.project.application.port.MilestoneRepository;
import org.ngplatform.project.application.port.OrganisationDirectory;
import org.ngplatform.project.application.port.ProjectRepository;
import org.ngplatform.project.application.port.ReviewNoteRepository;
import org.ngplatform.project.application.port.RewardOfferRepository;
import org.ngplatform.project.domain.OfferStatus;
import org.ngplatform.project.domain.Project;
import org.ngplatform.project.domain.ProjectRole;
import org.ngplatform.project.domain.ProjectStatus;
import org.ngplatform.project.domain.ReviewNote;
import org.ngplatform.project.domain.StateChange;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * The project state machine's use cases (LLD 23.2). Every change publishes ProjectStateChanged; reaching OPEN
 * also publishes ProjectOpened. Public listings are cleared after every change.
 */
@ApplicationScoped
public class LifecycleService {

    private final ProjectRepository projects;
    private final MilestoneRepository milestones;
    private final RewardOfferRepository offers;
    private final MemberRepository members;
    private final ReviewNoteRepository notes;
    private final OrganisationDirectory organisations;
    private final ProjectAccess access;
    private final ProjectService service;
    private final ProjectQueries queries;
    private final Outbox outbox;
    private final Clock clock;

    @Inject
    public LifecycleService(ProjectRepository projects, MilestoneRepository milestones,
                            RewardOfferRepository offers, MemberRepository members, ReviewNoteRepository notes,
                            OrganisationDirectory organisations, ProjectAccess access, ProjectService service,
                            ProjectQueries queries, @PlatformModule("project") Outbox outbox, Clock clock) {
        this.projects = projects;
        this.milestones = milestones;
        this.offers = offers;
        this.members = members;
        this.notes = notes;
        this.organisations = organisations;
        this.access = access;
        this.service = service;
        this.queries = queries;
        this.outbox = outbox;
        this.clock = clock;
    }

    /** Owner: DRAFT -> IN_REVIEW. Vetted status from the person context, else from OrganisationChanged. */
    @Transactional
    public ProjectView submit(UUID projectId, Caller caller) {
        Project p = access.withRole(projectId, caller, ProjectRole.OWNER);
        boolean vetted = caller.organisationVetted(p.organisationId())
                .or(() -> organisations.find(p.organisationId()).map(OrganisationDirectory.OrganisationInfo::vetted))
                .orElse(false);
        long liveOffers = offers.listByProject(projectId).stream()
                .filter(o -> o.status() != OfferStatus.WITHDRAWN).count();
        StateChange change = p.submit(vetted, milestones.listByProject(projectId).size(), (int) liveOffers);
        return finish(p, change, caller.personIdOrNull());
    }

    /** Moderator: IN_REVIEW -> DRAFT with reasons. */
    @Transactional
    public ProjectView returnToOwner(UUID projectId, Caller caller, String reasons) {
        Project p = access.load(projectId);
        StateChange change = p.returnToDraft(reasons);
        notes.save(new ReviewNote(Ids.newId(), projectId, caller.subject(), reasons, OffsetDateTime.now(clock)));
        return finish(p, change, caller.personIdOrNull());
    }

    /** Moderator: IN_REVIEW -> OPEN, funded before open. */
    @Transactional
    public ProjectView open(UUID projectId, Caller caller) {
        Project p = access.load(projectId);
        OffsetDateTime now = OffsetDateTime.now(clock);
        StateChange change = p.open(offers.listByProject(projectId), now);
        outbox.publish(ProjectEvents.OPENED, projectId, new ProjectEvents.ProjectOpened(projectId,
                p.organisationId(), p.title(), p.domainId(), p.skillIds(), p.capacity(), now));
        return finish(p, change, caller.personIdOrNull());
    }

    @Transactional
    public ProjectView start(UUID projectId, Caller caller) {
        Project p = access.withRole(projectId, caller, ProjectRole.OWNER);
        StateChange change = p.start(members.countActive(projectId), OffsetDateTime.now(clock));
        return finish(p, change, caller.personIdOrNull());
    }

    @Transactional
    public ProjectView pause(UUID projectId, Caller caller, String reason) {
        Project p = access.withRole(projectId, caller, ProjectRole.OWNER);
        return finish(p, p.pause(reason), caller.personIdOrNull());
    }

    @Transactional
    public ProjectView resume(UUID projectId, Caller caller) {
        Project p = access.withRole(projectId, caller, ProjectRole.OWNER);
        return finish(p, p.resume(OffsetDateTime.now(clock)), caller.personIdOrNull());
    }

    @Transactional
    public ProjectView complete(UUID projectId, Caller caller) {
        Project p = access.withRole(projectId, caller, ProjectRole.OWNER);
        StateChange change = p.complete(milestones.listByProject(projectId), OffsetDateTime.now(clock));
        return finish(p, change, caller.personIdOrNull());
    }

    @Transactional
    public ProjectView abandon(UUID projectId, Caller caller, String reason) {
        Project p = access.withRole(projectId, caller, ProjectRole.OWNER);
        return finish(p, p.abandon(reason), caller.personIdOrNull());
    }

    /** Used by the event handlers and the inactivity job: save, publish, clear listings. */
    void record(Project p, StateChange change, UUID changedBy) {
        projects.save(p);
        outbox.publish(ProjectEvents.STATE_CHANGED, p.id(), new ProjectEvents.ProjectStateChanged(p.id(),
                p.organisationId(), change.from(), change.to(), change.reason(), changedBy));
        if (p.status() != change.from() && (Project.PUBLIC.contains(change.from())
                || Project.PUBLIC.contains(change.to()) || change.to() == ProjectStatus.ABANDONED)) {
            queries.evictListings();
        }
    }

    private ProjectView finish(Project p, StateChange change, UUID changedBy) {
        record(p, change, changedBy);
        return service.view(p);
    }
}
