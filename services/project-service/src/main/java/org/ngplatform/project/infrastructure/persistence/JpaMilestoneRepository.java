package org.ngplatform.project.infrastructure.persistence;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.project.application.port.MilestoneRepository;
import org.ngplatform.project.domain.Milestone;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class JpaMilestoneRepository implements MilestoneRepository {

    private final MilestoneEntities store;

    @Inject
    public JpaMilestoneRepository(MilestoneEntities store) {
        this.store = store;
    }

    @Override
    public Optional<Milestone> find(UUID projectId, UUID milestoneId) {
        return store.findByIdOptional(milestoneId).filter(e -> e.projectId.equals(projectId))
                .map(JpaMilestoneRepository::toDomain);
    }

    @Override
    public List<Milestone> listByProject(UUID projectId) {
        return store.find("projectId = ?1 order by position, id", projectId).list().stream()
                .map(JpaMilestoneRepository::toDomain).toList();
    }

    @Override
    public void save(Milestone m) {
        MilestoneEntity e = store.findByIdOptional(m.id()).orElse(null);
        boolean created = e == null;
        if (created) {
            e = new MilestoneEntity();
            e.id = m.id();
            e.projectId = m.projectId();
        }
        e.position = m.position();
        e.title = m.title();
        e.description = m.description();
        e.dueOn = m.dueOn();
        e.weight = m.weight();
        e.status = m.status();
        e.signedOffBy = m.signedOffBy();
        e.signedOffAt = m.signedOffAt();
        if (created) {
            store.persist(e);
        }
    }

    private static Milestone toDomain(MilestoneEntity e) {
        return new Milestone(e.id, e.projectId, e.position, e.title, e.description, e.dueOn, e.weight, e.status,
                e.signedOffBy, e.signedOffAt);
    }
}
