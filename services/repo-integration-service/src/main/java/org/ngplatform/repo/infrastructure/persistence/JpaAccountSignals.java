package org.ngplatform.repo.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.repo.application.port.AccountSignalsStore;
import org.ngplatform.repo.domain.AccountSignals;

import java.time.OffsetDateTime;
import java.util.Optional;

/** account_signals (LLD 23.5), in native SQL. */
@ApplicationScoped
public class JpaAccountSignals implements AccountSignalsStore {

    private final EntityManager em;

    @Inject
    public JpaAccountSignals(@PersistenceUnit("repo") EntityManager em) {
        this.em = em;
    }

    @Override
    public Optional<AccountSignals> find(long externalAccountId) {
        return Sql.query(em, "select external_account_id, login, account_created_at, suspended, public_repos, "
                        + "fetched_at from repo.account_signals where external_account_id = ?1")
                .setParameter(1, externalAccountId).getResultList().stream().findFirst().map(o -> {
                    Object[] r = (Object[]) o;
                    return new AccountSignals(((Number) r[0]).longValue(), (String) r[1], Sql.time(r[2]),
                            (Boolean) r[3], ((Number) r[4]).intValue(), Sql.time(r[5]));
                });
    }

    @Override
    public void save(AccountSignals s) {
        Sql.query(em, "insert into repo.account_signals (external_account_id, login, account_created_at, suspended, "
                        + "public_repos, fetched_at) values (?1, ?2, ?3, ?4, ?5, ?6) on conflict (external_account_id) "
                        + "do update set login = excluded.login, account_created_at = excluded.account_created_at, "
                        + "suspended = excluded.suspended, public_repos = excluded.public_repos, "
                        + "fetched_at = excluded.fetched_at")
                .setParameter(1, s.externalAccountId()).setParameter(2, s.login())
                .setParameter(3, s.accountCreatedAt(), OffsetDateTime.class).setParameter(4, s.suspended())
                .setParameter(5, s.publicRepos()).setParameter(6, s.fetchedAt()).executeUpdate();
    }
}
