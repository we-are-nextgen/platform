package org.ngplatform.project.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;
import org.ngplatform.project.application.port.OrganisationDirectory;
import org.ngplatform.project.application.port.ProjectRepository;
import org.ngplatform.project.application.port.RewardOfferRepository;
import org.ngplatform.project.domain.Project;
import org.ngplatform.project.domain.StateChange;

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

    @Inject
    public EventHandlers(RewardOfferRepository offers, ProjectRepository projects,
                         OrganisationDirectory organisations, LifecycleService lifecycle) {
        this.offers = offers;
        this.projects = projects;
        this.organisations = organisations;
        this.lifecycle = lifecycle;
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

    /** contribution-service: submissions and attestations are project activity. */
    public void activity(UUID projectId, OffsetDateTime at) {
        projects.findById(projectId).ifPresent(p -> {
            p.touch(at);
            projects.save(p);
        });
    }
}
