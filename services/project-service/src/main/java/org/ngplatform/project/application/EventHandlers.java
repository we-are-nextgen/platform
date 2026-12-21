package org.ngplatform.project.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.project.application.events.ProjectEvents;
import org.ngplatform.project.application.port.ApplicationRepository;
import org.ngplatform.project.application.port.MemberRepository;
import org.ngplatform.project.application.port.OrganisationDirectory;
import org.ngplatform.project.application.port.ProjectRepository;
import org.ngplatform.project.application.port.RewardOfferRepository;
import org.ngplatform.project.domain.Project;
import org.ngplatform.project.domain.ProjectRole;
import org.ngplatform.project.domain.StateChange;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Reactions to other services' events (LLD 23.2). Each runs inside the inbox transaction, so a redelivered
 * event is skipped and a failure rolls back together with the inbox record.
 */
@ApplicationScoped
public class EventHandlers {

    private static final Logger LOG = Logger.getLogger(EventHandlers.class);

    private final RewardOfferRepository offers;
    private final ProjectRepository projects;
    private final OrganisationDirectory organisations;
    private final LifecycleService lifecycle;
    private final ApplicationRepository applications;
    private final MemberRepository members;
    private final Outbox outbox;
    private final Clock clock;

    @Inject
    public EventHandlers(RewardOfferRepository offers, ProjectRepository projects,
                         OrganisationDirectory organisations, LifecycleService lifecycle,
                         ApplicationRepository applications, MemberRepository members,
                         @PlatformModule("project") Outbox outbox, Clock clock) {
        this.offers = offers;
        this.projects = projects;
        this.organisations = organisations;
        this.lifecycle = lifecycle;
        this.applications = applications;
        this.members = members;
        this.outbox = outbox;
        this.clock = clock;
    }

    /** reward-service: RewardCommitted marks the offer COMMITTED (funded before open). */
    public void rewardCommitted(UUID projectId, UUID offerId) {
        offers.find(projectId, offerId).ifPresentOrElse(o -> {
            if (o.commit()) {
                offers.save(o);
            }
        }, () -> LOG.warnf("RewardCommitted for unknown offer %s of project %s ignored", offerId, projectId));
    }

    /** reward-service: RewardCommitmentWithdrawn marks the offer WITHDRAWN. */
    public void rewardCommitmentWithdrawn(UUID projectId, UUID offerId) {
        offers.find(projectId, offerId).ifPresent(o -> {
            if (o.withdraw()) {
                offers.save(o);
            }
        });
    }

    /** profile-service: OrganisationChanged keeps the local organisation name and status. */
    public void organisationChanged(UUID organisationId, String name, String status) {
        organisations.save(new OrganisationDirectory.OrganisationInfo(organisationId, name, status));
    }

    /** trust-safety-service: a PROJECT_SUSPENSION pauses the project. */
    public void sanctionApplied(String subjectType, UUID subjectId, String type, String reason) {
        if (!"PROJECT".equals(subjectType) || !"PROJECT_SUSPENSION".equals(type)) {
            return;
        }
        projects.findById(subjectId).ifPresent(p -> {
            StateChange change = p.suspend(reason);
            if (change == null) {
                projects.save(p);
            } else {
                lifecycle.record(p, change, null);
            }
        });
    }

    /** trust-safety-service: the suspension ended; the owner can resume the project. */
    public void sanctionLifted(String subjectType, UUID subjectId, String type) {
        if (!"PROJECT".equals(subjectType) || !"PROJECT_SUSPENSION".equals(type)) {
            return;
        }
        projects.findById(subjectId).filter(Project::liftSuspension).ifPresent(projects::save);
    }

    /**
     * profile-service: PersonErased. Applications lose their text and open ones are withdrawn; the person leaves
     * every team. Rows keep the person ID, which no longer leads to a person, because attestations refer to them.
     * The owner of a project stays its owner: with nobody active, the inactivity job warns and then abandons it.
     */
    public void personErased(UUID personId) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        applications.allByPerson(personId).forEach(a -> {
            a.erase(now);
            applications.save(a);
        });
        members.activeByPerson(personId).forEach(m -> {
            if (m.role() == ProjectRole.OWNER) {
                LOG.warnf("The owner of project %s was erased", m.projectId());
                return;
            }
            m.remove(now);
            members.save(m);
            outbox.publish(ProjectEvents.MEMBER_REMOVED, m.projectId(),
                    new ProjectEvents.ProjectMemberRemoved(m.projectId(), personId, "Account erased"));
        });
    }

    /** contribution-service: submissions and attestations are project activity. */
    public void activity(UUID projectId, OffsetDateTime at) {
        projects.findById(projectId).ifPresent(p -> {
            p.touch(at);
            projects.save(p);
        });
    }
}
