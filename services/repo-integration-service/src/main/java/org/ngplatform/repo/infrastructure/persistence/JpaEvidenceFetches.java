package org.ngplatform.repo.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.repo.application.port.EvidenceFetches;
import org.ngplatform.repo.domain.EvidenceKind;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** evidence_fetch, in native SQL. */
@ApplicationScoped
public class JpaEvidenceFetches implements EvidenceFetches {

    private static final String COLUMNS = "id, contribution_id, evidence_id, project_id, linked_repository_id, kind, "
            + "external_ref, attempts, version";
    private static final String RENEW = "contribution_id = excluded.contribution_id, project_id = "
            + "coalesce(excluded.project_id, evidence_fetch.project_id), linked_repository_id = "
            + "excluded.linked_repository_id, kind = excluded.kind, external_ref = excluded.external_ref, "
            + "status = 'PENDING', version = evidence_fetch.version + 1, attempts = 0, "
            + "next_attempt_at = excluded.next_attempt_at, last_error = null, updated_at = excluded.updated_at";

    private final EntityManager em;

    @Inject
    public JpaEvidenceFetches(@PersistenceUnit("repo") EntityManager em) {
        this.em = em;
    }

    @Override
    public void request(Job job, OffsetDateTime now) {
        String conflict = job.requested()
                ? "on conflict (evidence_id) where evidence_id is not null do update set " + RENEW
                : "on conflict (linked_repository_id, kind, external_ref) where evidence_id is null do update set "
                + RENEW;
        Sql.query(em, "insert into repo.evidence_fetch (id, contribution_id, evidence_id, project_id, "
                        + "linked_repository_id, kind, external_ref, status, next_attempt_at, created_at, updated_at) "
                        + "values (?1, ?2, ?3, ?4, ?5, ?6, ?7, 'PENDING', ?8, ?8, ?8) " + conflict)
                .setParameter(1, job.id()).setParameter(2, job.contributionId(), UUID.class)
                .setParameter(3, job.evidenceId(), UUID.class).setParameter(4, job.projectId(), UUID.class)
                .setParameter(5, job.linkedRepositoryId()).setParameter(6, job.kind().name())
                .setParameter(7, job.externalRef()).setParameter(8, now).executeUpdate();
    }

    @Override
    public List<UUID> due(OffsetDateTime now, int limit) {
        return Sql.query(em, "select id from repo.evidence_fetch where status = 'PENDING' and next_attempt_at <= ?1 "
                        + "order by next_attempt_at limit ?2")
                .setParameter(1, now).setParameter(2, limit).getResultList().stream().map(Sql::uuid).toList();
    }

    @Override
    public Optional<Job> claim(UUID id, OffsetDateTime now, OffsetDateTime leaseUntil) {
        List<Object> rows = Sql.query(em, "select " + COLUMNS + " from repo.evidence_fetch where id = ?1 "
                        + "and status = 'PENDING' and next_attempt_at <= ?2 for update skip locked")
                .setParameter(1, id).setParameter(2, now).getResultList();
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Sql.query(em, "update repo.evidence_fetch set next_attempt_at = ?2 where id = ?1")
                .setParameter(1, id).setParameter(2, leaseUntil).executeUpdate();
        Object[] r = (Object[]) rows.get(0);
        return Optional.of(new Job(Sql.uuid(r[0]), Sql.uuid(r[1]), Sql.uuid(r[2]), Sql.uuid(r[3]), Sql.uuid(r[4]),
                EvidenceKind.valueOf((String) r[5]), (String) r[6], ((Number) r[7]).intValue(),
                ((Number) r[8]).intValue()));
    }

    @Override
    public void done(UUID id, int version, OffsetDateTime now) {
        Sql.query(em, "update repo.evidence_fetch set status = 'DONE', last_error = null, updated_at = ?3 "
                        + "where id = ?1 and version = ?2")
                .setParameter(1, id).setParameter(2, version).setParameter(3, now).executeUpdate();
    }

    @Override
    public void retryAt(UUID id, int version, int attempts, String error, OffsetDateTime at) {
        Sql.query(em, "update repo.evidence_fetch set attempts = ?3, last_error = ?4, next_attempt_at = ?5, "
                        + "updated_at = now() where id = ?1 and version = ?2")
                .setParameter(1, id).setParameter(2, version).setParameter(3, attempts)
                .setParameter(4, error, String.class).setParameter(5, at).executeUpdate();
    }

    @Override
    public void failed(UUID id, int version, int attempts, String error, OffsetDateTime now) {
        Sql.query(em, "update repo.evidence_fetch set status = 'FAILED', attempts = ?3, last_error = ?4, "
                        + "updated_at = ?5 where id = ?1 and version = ?2")
                .setParameter(1, id).setParameter(2, version).setParameter(3, attempts)
                .setParameter(4, error, String.class).setParameter(5, now).executeUpdate();
    }

    @Override
    public Optional<UUID> projectOfContribution(UUID contributionId) {
        return Sql.query(em, "select project_id from repo.evidence_fetch where contribution_id = ?1 "
                        + "and project_id is not null limit 1")
                .setParameter(1, contributionId).getResultList().stream().findFirst().map(Sql::uuid);
    }

    @Override
    public int deleteFinishedBefore(OffsetDateTime before) {
        return Sql.query(em, "delete from repo.evidence_fetch where status in ('DONE', 'FAILED') and updated_at < ?1")
                .setParameter(1, before).executeUpdate();
    }
}
