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
import org.ngplatform.project.application.port.RewardOfferRepository;
import org.ngplatform.project.domain.Project;
import org.ngplatform.project.domain.ProjectErrors;
import org.ngplatform.project.domain.ProjectRole;
import org.ngplatform.project.domain.RewardOffer;
import org.ngplatform.project.domain.RewardType;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Reward offers, changed by the owner before the project opens. The funder commits each offer in reward-service
 * (D19: funder-supplied codes); this service only records the offer and, from RewardCommitted, its commitment.
 * Adding and removing an offer publishes RewardOfferAdded and RewardOfferRemoved, so reward-service knows the offer's
 * type, funder, quantity and milestone (#45).
 */
@ApplicationScoped
public class RewardOfferService {

    private final RewardOfferRepository offers;
    private final MilestoneRepository milestones;
    private final ProjectAccess access;
    private final Outbox outbox;

    @Inject
    public RewardOfferService(RewardOfferRepository offers, MilestoneRepository milestones, ProjectAccess access,
                              @PlatformModule("project") Outbox outbox) {
        this.offers = offers;
        this.milestones = milestones;
        this.access = access;
        this.outbox = outbox;
    }

    @Transactional
    public RewardOffer create(UUID projectId, Caller caller, UUID milestoneId, RewardType type,
                              UUID funderOrganisationId, BigDecimal approxValue, String currency, int quantity) {
        Project project = access.withRole(projectId, caller, ProjectRole.OWNER);
        project.requireOffersEditable();
        if (milestoneId != null && milestones.find(projectId, milestoneId).isEmpty()) {
            throw Errors.notFound(ProjectErrors.MILESTONE_NOT_FOUND, "No milestone " + milestoneId);
        }
        RewardOffer offer = RewardOffer.offer(Ids.newId(), projectId, milestoneId, type, funderOrganisationId,
                approxValue, currency, quantity);
        offers.save(offer);
        outbox.publish(ProjectEvents.REWARD_OFFER_ADDED, projectId, new ProjectEvents.RewardOfferAdded(offer.id(),
                projectId, project.organisationId(), milestoneId, type.name(), funderOrganisationId, quantity));
        return offer;
    }

    @Transactional
    public void delete(UUID projectId, UUID offerId, Caller caller) {
        Project project = access.withRole(projectId, caller, ProjectRole.OWNER);
        project.requireOffersEditable();
        RewardOffer offer = offers.find(projectId, offerId).orElseThrow(() ->
                Errors.notFound(ProjectErrors.REWARD_OFFER_NOT_FOUND, "No reward offer " + offerId));
        offer.requireDeletable();
        offers.delete(offerId);
        outbox.publish(ProjectEvents.REWARD_OFFER_REMOVED, projectId,
                new ProjectEvents.RewardOfferRemoved(offerId, projectId));
    }
}
