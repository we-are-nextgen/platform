package org.ngplatform.repo.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.repo.application.port.LinkedRepositories;
import org.ngplatform.repo.domain.LinkStatus;
import org.ngplatform.repo.domain.LinkedRepository;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** linked_repository (LLD 23.5), in native SQL. */
@ApplicationScoped
public class JpaLinkedRepositories implements LinkedRepositories {

    private static final String COLUMNS = "id, installation_id, project_id, external_repo_id, full_name, "
            + "default_branch, private, public_evidence, status";
    private static final UUID NONE = new UUID(0, 0);

    private final EntityManager em;

    @Inject
    public JpaLinkedRepositories(@PersistenceUnit("repo") EntityManager em) {
        this.em = em;
    }

    @Override
    public Optional<LinkedRepository> findById(UUID id) {
        return one(Sql.query(em, "select " + COLUMNS + " from repo.linked_repository where id = ?1")
                .setParameter(1, id).getResultList());
    }

    @Override
    public Optional<LinkedRepository> findForUpdate(UUID installationId, long externalRepoId) {
        return one(Sql.query(em, "select " + COLUMNS + " from repo.linked_repository "
                        + "where installation_id = ?1 and external_repo_id = ?2 for update")
                .setParameter(1, installationId).setParameter(2, externalRepoId).getResultList());
    }

    @Override
    public Optional<LinkedRepository> findLinkedForUpdate(long externalRepoId) {
        return one(Sql.query(em, "select " + COLUMNS + " from repo.linked_repository "
                        + "where external_repo_id = ?1 and status = 'LINKED' for update")
                .setParameter(1, externalRepoId).getResultList());
    }

    @Override
    public Optional<LinkedRepository> findLinked(long externalRepoId) {
        return one(Sql.query(em, "select " + COLUMNS + " from repo.linked_repository "
                        + "where external_repo_id = ?1 and status = 'LINKED'")
                .setParameter(1, externalRepoId).getResultList());
    }

    @Override
    public void insert(LinkedRepository r) {
        OffsetDateTime now = OffsetDateTime.now();
        Sql.query(em, "insert into repo.linked_repository (id, installation_id, project_id, external_repo_id, "
                        + "full_name, default_branch, private, public_evidence, status, created_at, updated_at) "
                        + "values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?10)")
                .setParameter(1, r.id()).setParameter(2, r.installationId()).setParameter(3, r.projectId())
                .setParameter(4, r.externalRepoId()).setParameter(5, r.fullName())
                .setParameter(6, r.defaultBranch(), String.class).setParameter(7, r.privateRepository())
                .setParameter(8, r.publicEvidence()).setParameter(9, r.status().name()).setParameter(10, now)
                .executeUpdate();
    }

    @Override
    public void update(LinkedRepository r) {
        Sql.query(em, "update repo.linked_repository set project_id = ?2, full_name = ?3, default_branch = ?4, "
                        + "private = ?5, public_evidence = ?6, status = ?7, updated_at = ?8 where id = ?1")
                .setParameter(1, r.id()).setParameter(2, r.projectId()).setParameter(3, r.fullName())
                .setParameter(4, r.defaultBranch(), String.class).setParameter(5, r.privateRepository())
                .setParameter(6, r.publicEvidence()).setParameter(7, r.status().name())
                .setParameter(8, OffsetDateTime.now()).executeUpdate();
    }

    @Override
    public List<LinkedRepository> forProject(UUID projectId, UUID after, int limit) {
        return all(Sql.query(em, "select " + COLUMNS + " from repo.linked_repository where project_id = ?1 "
                        + "and status in ('LINKED', 'ACCESS_LOST') and id > ?2 order by id limit ?3")
                .setParameter(1, projectId).setParameter(2, after == null ? NONE : after)
                .setParameter(3, limit).getResultList());
    }

    @Override
    public Map<Long, UUID> linkedProjects(Collection<Long> externalRepoIds) {
        Map<Long, UUID> out = new HashMap<>();
        for (Object o : Sql.query(em, "select external_repo_id, project_id from repo.linked_repository "
                        + "where status = 'LINKED' and external_repo_id in (?1)")
                .setParameter(1, externalRepoIds).getResultList()) {
            Object[] r = (Object[]) o;
            out.put(((Number) r[0]).longValue(), Sql.uuid(r[1]));
        }
        return out;
    }

    @Override
    public List<LinkedRepository> linkedForInstallationForUpdate(UUID installationId,
                                                                 Collection<Long> externalRepoIds) {
        if (externalRepoIds == null) {
            return all(Sql.query(em, "select " + COLUMNS + " from repo.linked_repository "
                            + "where installation_id = ?1 and status = 'LINKED' order by id for update")
                    .setParameter(1, installationId).getResultList());
        }
        return all(Sql.query(em, "select " + COLUMNS + " from repo.linked_repository where installation_id = ?1 "
                        + "and status = 'LINKED' and external_repo_id in (?2) order by id for update")
                .setParameter(1, installationId).setParameter(2, externalRepoIds).getResultList());
    }

    @Override
    public List<UUID> linkedInProjectsClosedBefore(OffsetDateTime before, int limit) {
        return Sql.query(em, "select r.id from repo.linked_repository r join repo.project_ref p "
                        + "on p.project_id = r.project_id where r.status = 'LINKED' "
                        + "and p.state in ('COMPLETED', 'ABANDONED') and p.state_changed_at < ?1 "
                        + "order by r.id limit ?2")
                .setParameter(1, before).setParameter(2, limit).getResultList().stream().map(Sql::uuid).toList();
    }

    private static Optional<LinkedRepository> one(List<Object> rows) {
        return rows.stream().findFirst().map(r -> map((Object[]) r));
    }

    private static List<LinkedRepository> all(List<Object> rows) {
        return rows.stream().map(r -> map((Object[]) r)).toList();
    }

    private static LinkedRepository map(Object[] r) {
        return new LinkedRepository(Sql.uuid(r[0]), Sql.uuid(r[1]), Sql.uuid(r[2]), ((Number) r[3]).longValue(),
                (String) r[4], (String) r[5], (Boolean) r[6], (Boolean) r[7], LinkStatus.valueOf((String) r[8]));
    }
}
