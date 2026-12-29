package org.ngplatform.trustsafety.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.trustsafety.application.port.Reports;

import java.time.OffsetDateTime;
import java.util.UUID;

/** trust_safety.report, in native SQL. */
@ApplicationScoped
public class JpaReports implements Reports {

    private final EntityManager em;

    @Inject
    public JpaReports(@PersistenceUnit("trust-safety") EntityManager em) {
        this.em = em;
    }

    @Override
    public void save(Report r) {
        Sql.query(em, """
                insert into trust_safety.report (id, case_id, reporter_id, subject_type, subject_id, category, detail,
                    created_at) values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8)
                """).setParameter(1, r.id()).setParameter(2, r.caseId()).setParameter(3, r.reporterId(), UUID.class)
                .setParameter(4, r.subjectType()).setParameter(5, r.subjectId()).setParameter(6, r.category())
                .setParameter(7, r.detail()).setParameter(8, r.createdAt()).executeUpdate();
    }

    @Override
    public Report find(UUID id) {
        Object[] a = (Object[]) Sql.query(em, """
                select id, case_id, reporter_id, subject_type, subject_id, category, detail, created_at
                  from trust_safety.report where id = ?1
                """).setParameter(1, id).getSingleResult();
        return new Report(Sql.uuid(a[0]), Sql.uuid(a[1]), Sql.uuid(a[2]), Sql.str(a[3]), Sql.uuid(a[4]),
                Sql.str(a[5]), Sql.str(a[6]), Sql.time(a[7]));
    }

    @Override
    public long countSince(UUID reporterId, OffsetDateTime since) {
        return Sql.longOf(Sql.query(em, "select count(*) from trust_safety.report where reporter_id = ?1 and created_at > ?2")
                .setParameter(1, reporterId).setParameter(2, since).getSingleResult());
    }

    @Override
    public void erase(UUID personId) {
        Sql.query(em, "update trust_safety.report set reporter_id = null where reporter_id = ?1")
                .setParameter(1, personId).executeUpdate();
    }
}
