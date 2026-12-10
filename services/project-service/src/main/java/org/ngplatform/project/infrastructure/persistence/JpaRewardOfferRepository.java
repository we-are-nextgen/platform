package org.ngplatform.project.infrastructure.persistence;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.project.application.port.RewardOfferRepository;
import org.ngplatform.project.domain.RewardOffer;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class JpaRewardOfferRepository implements RewardOfferRepository {

    private final RewardOfferEntities store;

    @Inject
    public JpaRewardOfferRepository(RewardOfferEntities store) {
        this.store = store;
    }

    @Override
    public Optional<RewardOffer> find(UUID projectId, UUID offerId) {
        return store.findByIdOptional(offerId).filter(e -> e.projectId.equals(projectId))
                .map(JpaRewardOfferRepository::toDomain);
    }

    @Override
    public List<RewardOffer> listByProject(UUID projectId) {
        return store.find("projectId = ?1 order by id", projectId).list().stream()
                .map(JpaRewardOfferRepository::toDomain).toList();
    }

    @Override
    public List<RewardOffer> listByProjects(Collection<UUID> projectIds) {
        if (projectIds.isEmpty()) {
            return List.of();
        }
        return store.find("projectId in ?1", projectIds).list().stream()
                .map(JpaRewardOfferRepository::toDomain).toList();
    }

    @Override
    public void save(RewardOffer o) {
        RewardOfferEntity e = store.findByIdOptional(o.id()).orElse(null);
        if (e != null) {
            e.status = o.status();
            return;
        }
        e = new RewardOfferEntity();
        e.id = o.id();
        e.projectId = o.projectId();
        e.milestoneId = o.milestoneId();
        e.type = o.type();
        e.funderOrganisationId = o.funderOrganisationId();
        e.approxValue = o.approxValue();
        e.currency = o.currency();
        e.quantity = o.quantity();
        e.status = o.status();
        store.persist(e);
    }

    @Override
    public void delete(UUID offerId) {
        store.deleteById(offerId);
    }

    private static RewardOffer toDomain(RewardOfferEntity e) {
        return new RewardOffer(e.id, e.projectId, e.milestoneId, e.type, e.funderOrganisationId, e.approxValue,
                e.currency, e.quantity, e.status);
    }
}
