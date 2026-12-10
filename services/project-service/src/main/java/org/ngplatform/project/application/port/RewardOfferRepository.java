package org.ngplatform.project.application.port;

import org.ngplatform.project.domain.RewardOffer;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RewardOfferRepository {

    Optional<RewardOffer> find(UUID projectId, UUID offerId);

    List<RewardOffer> listByProject(UUID projectId);

    List<RewardOffer> listByProjects(Collection<UUID> projectIds);

    void save(RewardOffer offer);

    void delete(UUID offerId);
}
