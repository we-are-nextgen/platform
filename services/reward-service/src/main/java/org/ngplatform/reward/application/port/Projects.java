package org.ngplatform.reward.application.port;

import org.ngplatform.reward.domain.RewardOffer;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** What reward-service knows about projects, from project-service events (#45). */
public interface Projects {

    void offerAdded(RewardOffer offer);

    void offerRemoved(UUID offerId);

    Optional<RewardOffer> offer(UUID offerId);

    void memberAdded(UUID projectId, UUID personId, String role);

    void memberRemoved(UUID projectId, UUID personId);

    boolean isOwner(UUID projectId, UUID personId);

    void state(UUID projectId, UUID organisationId, String status, OffsetDateTime at);

    /** The project's status; empty for a draft that has not changed state yet. */
    Optional<String> status(UUID projectId);

    void erase(UUID personId);
}
