package org.ngplatform.trustsafety.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.hibernate.query.NativeQuery;
import org.ngplatform.trustsafety.application.port.Sanctions;
import org.ngplatform.trustsafety.domain.Appeal;
import org.ngplatform.trustsafety.domain.AppealStatus;
import org.ngplatform.trustsafety.domain.Sanction;
import org.ngplatform.trustsafety.domain.SanctionStatus;
import org.ngplatform.trustsafety.domain.SanctionSubject;
import org.ngplatform.trustsafety.domain.SanctionType;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** trust_safety.sanction and appeal, in native SQL. */
@ApplicationScoped
public class JpaSanctions implements Sanctions {

    private static final String COLUMNS = "id, case_id, subject_type, subject_id, type, reason, until, status, "
            + "applied_by, applied_at, lifted_at, lift_reason, version";
    private static final String APPEAL_COLUMNS = "id, sanction_id, case_id, appellant_id, statement, status, "
            + "created_at, decided_at";

    private final EntityManager em;

    @Inject
    public JpaSanctions(@PersistenceUnit("trust-safety") EntityManager em) {
        this.em = em;
    }

    @Override
    public void save(Sanction s) {
        Sql.query(em, "insert into trust_safety.sanction (" + COLUMNS + ") "
                        + "values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13)")
                .setParameter(1, s.id()).setParameter(2, s.caseId()).setParameter(3, s.subjectType().name())
                .setParameter(4, s.subjectId()).setParameter(5, s.type().name()).setParameter(6, s.reason())
                .setParameter(7, s.until(), OffsetDateTime.class).setParameter(8, s.status().name())
                .setParameter(9, s.appliedBy(), UUID.class).setParameter(10, s.appliedAt())
                .setParameter(11, s.liftedAt(), OffsetDateTime.class).setParameter(12, s.liftReason(), String.class)
                .setParameter(13, s.version()).executeUpdate();
    }

    @Override
    public void update(Sanction s) {
        Sql.query(em, """
                update trust_safety.sanction set status = ?2, lifted_at = ?3, lift_reason = ?4, version = ?5 where id = ?1
                """).setParameter(1, s.id()).setParameter(2, s.status().name())
                .setParameter(3, s.liftedAt(), OffsetDateTime.class).setParameter(4, s.liftReason(), String.class)
                .setParameter(5, s.version()).executeUpdate();
    }

    @Override
    public Optional<Sanction> find(UUID id) {
        return one("select " + COLUMNS + " from trust_safety.sanction where id = ?1", id);
    }

    @Override
    public Optional<Sanction> lock(UUID id) {
        return one("select " + COLUMNS + " from trust_safety.sanction where id = ?1 for update", id);
    }

    @Override
    public List<UUID> idsOfCase(UUID caseId) {
        return Sql.query(em, "select id from trust_safety.sanction where case_id = ?1 order by id")
                .setParameter(1, caseId).getResultList().stream().map(Sql::uuid).toList();
    }

    @Override
    public boolean otherActive(SanctionSubject subjectType, UUID subjectId, SanctionType type, UUID excluding) {
        return !Sql.query(em, """
                select 1 from trust_safety.sanction where subject_type = ?1 and subject_id = ?2 and type = ?3
                   and status = 'ACTIVE' and id <> ?4 limit 1
                """).setParameter(1, subjectType.name()).setParameter(2, subjectId).setParameter(3, type.name())
                .setParameter(4, excluding).getResultList().isEmpty();
    }

    @Override
    public List<Sanction> ofSubjects(UUID personId, Collection<UUID> organisationIds, UUID after, int limit) {
        StringBuilder sql = new StringBuilder("select " + COLUMNS + " from trust_safety.sanction where "
                + "((subject_type = 'PERSON' and subject_id = :person)");
        if (!organisationIds.isEmpty()) {
            sql.append(" or (subject_type = 'ORGANISATION' and subject_id in (:orgs))");
        }
        sql.append(")");
        if (after != null) {
            sql.append(" and id < :after");
        }
        sql.append(" order by id desc limit :limit");
        NativeQuery<Object> q = Sql.query(em, sql.toString()).setParameter("person", personId);
        if (!organisationIds.isEmpty()) {
            q.setParameter("orgs", organisationIds);
        }
        if (after != null) {
            q.setParameter("after", after);
        }
        return q.setParameter("limit", limit).getResultList().stream().map(r -> map((Object[]) r)).toList();
    }

    @Override
    public List<UUID> due(OffsetDateTime now, int limit) {
        return Sql.query(em, """
                select id from trust_safety.sanction where status = 'ACTIVE' and until is not null and until <= ?1
                 order by until limit ?2
                """).setParameter(1, now).setParameter(2, limit).getResultList().stream().map(Sql::uuid).toList();
    }

    @Override
    public void saveAppeal(Appeal a) {
        Sql.query(em, "insert into trust_safety.appeal (" + APPEAL_COLUMNS + ") values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8)")
                .setParameter(1, a.id()).setParameter(2, a.sanctionId()).setParameter(3, a.caseId())
                .setParameter(4, a.appellantId(), UUID.class).setParameter(5, a.statement())
                .setParameter(6, a.status().name()).setParameter(7, a.createdAt())
                .setParameter(8, a.decidedAt(), OffsetDateTime.class).executeUpdate();
    }

    @Override
    public void updateAppeal(Appeal a) {
        Sql.query(em, "update trust_safety.appeal set status = ?2, decided_at = ?3 where id = ?1")
                .setParameter(1, a.id()).setParameter(2, a.status().name())
                .setParameter(3, a.decidedAt(), OffsetDateTime.class).executeUpdate();
    }

    @Override
    public Optional<Appeal> appealOf(UUID sanctionId) {
        return appeal("select " + APPEAL_COLUMNS + " from trust_safety.appeal where sanction_id = ?1", sanctionId);
    }

    @Override
    public Optional<Appeal> appealOfCase(UUID caseId) {
        return appeal("select " + APPEAL_COLUMNS + " from trust_safety.appeal where case_id = ?1 for update", caseId);
    }

    @Override
    public void erase(UUID personId) {
        Sql.query(em, "update trust_safety.appeal set appellant_id = null where appellant_id = ?1")
                .setParameter(1, personId).executeUpdate();
        Sql.query(em, "update trust_safety.sanction set applied_by = null where applied_by = ?1")
                .setParameter(1, personId).executeUpdate();
    }

    private Optional<Sanction> one(String sql, UUID id) {
        return Sql.query(em, sql).setParameter(1, id).getResultList().stream().findFirst().map(r -> map((Object[]) r));
    }

    private Optional<Appeal> appeal(String sql, UUID id) {
        return Sql.query(em, sql).setParameter(1, id).getResultList().stream().findFirst().map(r -> {
            Object[] a = (Object[]) r;
            return new Appeal(Sql.uuid(a[0]), Sql.uuid(a[1]), Sql.uuid(a[2]), Sql.uuid(a[3]), Sql.str(a[4]),
                    AppealStatus.valueOf(Sql.str(a[5])), Sql.time(a[6]), Sql.time(a[7]));
        });
    }

    private static Sanction map(Object[] a) {
        return new Sanction(Sql.uuid(a[0]), Sql.uuid(a[1]), SanctionSubject.valueOf(Sql.str(a[2])), Sql.uuid(a[3]),
                SanctionType.valueOf(Sql.str(a[4])), Sql.str(a[5]), Sql.time(a[6]),
                SanctionStatus.valueOf(Sql.str(a[7])), Sql.uuid(a[8]), Sql.time(a[9]), Sql.time(a[10]),
                Sql.str(a[11]), Sql.longOf(a[12]));
    }
}
