package org.ngplatform.project.infrastructure.persistence;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.project.application.port.MemberRepository;
import org.ngplatform.project.domain.ProjectMember;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class JpaMemberRepository implements MemberRepository {

    private final ProjectMemberEntities store;

    @Inject
    public JpaMemberRepository(ProjectMemberEntities store) {
        this.store = store;
    }

    @Override
    public Optional<ProjectMember> findActive(UUID projectId, UUID personId) {
        return store.find("projectId = ?1 and personId = ?2 and leftAt is null", projectId, personId)
                .firstResultOptional().map(JpaMemberRepository::toDomain);
    }

    @Override
    public int countActive(UUID projectId) {
        return (int) store.count("projectId = ?1 and leftAt is null", projectId);
    }

    @Override
    public Map<UUID, Integer> countActive(Collection<UUID> projectIds) {
        Map<UUID, Integer> counts = new HashMap<>();
        if (projectIds.isEmpty()) {
            return counts;
        }
        store.getEntityManager().createQuery("""
                        select m.projectId, count(m) from ProjectMemberEntity m
                        where m.projectId in :ids and m.leftAt is null group by m.projectId""", Object[].class)
                .setParameter("ids", projectIds).getResultList()
                .forEach(row -> counts.put((UUID) row[0], ((Number) row[1]).intValue()));
        return counts;
    }

    @Override
    public List<ProjectMember> list(UUID projectId, UUID after, int max) {
        return store.find("projectId = ?1 and id > ?2 order by id", projectId,
                        after == null ? JpaProjectRepository.MIN : after)
                .page(0, max).list().stream().map(JpaMemberRepository::toDomain).toList();
    }

    @Override
    public List<ProjectMember> activeByPerson(UUID personId) {
        return store.list("personId = ?1 and leftAt is null", personId).stream()
                .map(JpaMemberRepository::toDomain).toList();
    }

    @Override
    public void save(ProjectMember m) {
        ProjectMemberEntity e = store.findByIdOptional(m.id()).orElse(null);
        if (e != null) {
            e.leftAt = m.leftAt();
            store.flush();
            return;
        }
        e = new ProjectMemberEntity();
        e.id = m.id();
        e.projectId = m.projectId();
        e.personId = m.personId();
        e.role = m.role();
        e.joinedAt = m.joinedAt();
        e.leftAt = m.leftAt();
        store.persist(e);
        store.flush();
    }

    private static ProjectMember toDomain(ProjectMemberEntity e) {
        return new ProjectMember(e.id, e.projectId, e.personId, e.role, e.joinedAt, e.leftAt);
    }
}
