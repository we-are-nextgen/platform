package org.ngplatform.repo.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.repo.application.port.Erasure;

import java.util.Collection;
import java.util.UUID;

/** Erasure across this module's tables, in native SQL. Webhook payloads are dropped by their own retention. */
@ApplicationScoped
public class JpaErasure implements Erasure {

    private final EntityManager em;

    @Inject
    public JpaErasure(@PersistenceUnit("repo") EntityManager em) {
        this.em = em;
    }

    @Override
    public int erase(UUID personId, Collection<Long> accounts) {
        int changed = Sql.query(em, "delete from repo.project_member where person_id = ?1")
                .setParameter(1, personId).executeUpdate();
        if (accounts.isEmpty()) {
            return changed;
        }
        changed += Sql.query(em, "delete from repo.account_signals where external_account_id in (?1)")
                .setParameter(1, accounts).executeUpdate();
        changed += Sql.query(em, "update repo.evidence_record set author_account_id = null, author_login = null "
                        + "where author_account_id in (?1)")
                .setParameter(1, accounts).executeUpdate();
        changed += Sql.query(em, "update repo.installation set installed_by_account_id = null "
                        + "where installed_by_account_id in (?1)")
                .setParameter(1, accounts).executeUpdate();
        return changed;
    }
}
