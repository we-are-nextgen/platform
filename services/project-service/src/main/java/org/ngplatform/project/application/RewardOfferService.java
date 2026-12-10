package org.ngplatform.project.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.ids.Ids;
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
 */
@ApplicationScoped
public class RewardOfferService {

    private final RewardOfferRepository offers;
    private final MilestoneRepository milestones;
    private final ProjectAccess access;

    @Inject
    public RewardOfferService(RewardOfferRepository offers, MilestoneRepository milestones, ProjectAccess access) {
        this.offers = offers;
        this.milestones = milestones;
        this.access = access;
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
    }
}
