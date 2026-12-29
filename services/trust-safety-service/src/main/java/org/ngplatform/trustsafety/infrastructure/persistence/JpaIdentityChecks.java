package org.ngplatform.trustsafety.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.trustsafety.application.port.IdentityChecks;
import org.ngplatform.trustsafety.domain.IdentityCheck;
import org.ngplatform.trustsafety.domain.IdentityReason;
import org.ngplatform.trustsafety.domain.IdentityStatus;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

/** trust_safety.identity_check, in native SQL. */
@ApplicationScoped
public class JpaIdentityChecks implements IdentityChecks {

    private static final String COLUMNS = "id, person_id, external_account_id, status, reasons, adult_declared_at, "
            + "checked_at, case_id, version";

    private final EntityManager em;

    @Inject
    public JpaIdentityChecks(@PersistenceUnit("trust-safety") EntityManager em) {
        this.em = em;
    }

    @Override
    public void save(IdentityCheck c) {
        Sql.query(em, "insert into trust_safety.identity_check (" + COLUMNS + ") "
                        + "values (?1, ?2, ?3, ?4, cast(?5 as text[]), ?6, ?7, ?8, ?9)")
                .setParameter(1, c.id()).setParameter(2, c.personId()).setParameter(3, c.externalAccountId(), Long.class)
                .setParameter(4, c.status().name()).setParameter(5, reasons(c))
                .setParameter(6, c.adultDeclaredAt(), OffsetDateTime.class).setParameter(7, c.checkedAt())
                .setParameter(8, c.caseId(), UUID.class).setParameter(9, c.version()).executeUpdate();
    }

    @Override
    public void update(IdentityCheck c) {
        Sql.query(em, """
                update trust_safety.identity_check set external_account_id = ?2, status = ?3, reasons = cast(?4 as text[]),
                    adult_declared_at = ?5, checked_at = ?6, case_id = ?7, version = ?8 where id = ?1
                """).setParameter(1, c.id()).setParameter(2, c.externalAccountId(), Long.class)
                .setParameter(3, c.status().name()).setParameter(4, reasons(c))
                .setParameter(5, c.adultDeclaredAt(), OffsetDateTime.class).setParameter(6, c.checkedAt())
                .setParameter(7, c.caseId(), UUID.class).setParameter(8, c.version()).executeUpdate();
    }

    @Override
    public Optional<IdentityCheck> ofPerson(UUID personId) {
        return one("select " + COLUMNS + " from trust_safety.identity_check where person_id = ?1", personId);
    }

    @Override
    public Optional<IdentityCheck> lock(UUID personId) {
        return one("select " + COLUMNS + " from trust_safety.identity_check where person_id = ?1 for update", personId);
    }

    @Override
    public void erase(UUID personId) {
        Sql.query(em, "delete from trust_safety.identity_check where person_id = ?1").setParameter(1, personId)
                .executeUpdate();
    }

    private Optional<IdentityCheck> one(String sql, UUID personId) {
        return Sql.query(em, sql).setParameter(1, personId).getResultList().stream().findFirst().map(r -> {
            Object[] a = (Object[]) r;
            return new IdentityCheck(Sql.uuid(a[0]), Sql.uuid(a[1]), Sql.longOrNull(a[2]),
                    IdentityStatus.valueOf(Sql.str(a[3])), Arrays.stream(texts(a[4])).map(IdentityReason::valueOf)
                    .toList(), Sql.time(a[5]), Sql.time(a[6]), Sql.uuid(a[7]), Sql.longOf(a[8]));
        });
    }

    /** A Postgres array literal such as {NO_LINKED_ACCOUNT,TERMS_NOT_ACCEPTED}; the values are enum names. */
    private static String reasons(IdentityCheck c) {
        return "{" + String.join(",", c.reasons().stream().map(Enum::name).toList()) + "}";
    }

    private static String[] texts(Object v) {
        if (v instanceof String[] s) {
            return s;
        }
        if (v instanceof Object[] o) {
            return Arrays.stream(o).map(Object::toString).toArray(String[]::new);
        }
        String s = v.toString();
        return s.length() <= 2 ? new String[0] : s.substring(1, s.length() - 1).split(",");
    }
}
