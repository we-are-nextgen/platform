package org.ngplatform.reward.domain;

import java.util.UUID;

/** A reward offer of project-service, known from RewardOfferAdded (#45). */
public record RewardOffer(UUID id, UUID projectId, UUID organisationId, UUID milestoneId, RewardType type,
                          UUID funderOrganisationId, int quantity, boolean removed) {
}
