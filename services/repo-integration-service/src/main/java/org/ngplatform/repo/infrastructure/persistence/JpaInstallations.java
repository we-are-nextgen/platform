package org.ngplatform.repo.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.repo.application.port.InstallationRepository;
import org.ngplatform.repo.domain.Installation;
import org.ngplatform.repo.domain.InstallationStatus;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** installation table (LLD 23.5), in native SQL. */
@ApplicationScoped
public class JpaInstallations implements InstallationRepository {

    private static final String COLUMNS = "id, external_installation_id, account_login, account_type, "
            + "installed_by_account_id, organisation_id, status";
    private static final UUID NONE = new UUID(0, 0);

    private final EntityManager em;

    @Inject
    public JpaInstallations(@PersistenceUnit("repo") EntityManager em) {
        this.em = em;
    }

    @Override
    public Optional<Installation> findById(UUID id) {
        return one(Sql.query(em, "select " + COLUMNS + " from repo.installation where id = ?1")
                .setParameter(1, id).getResultList());
    }

    @Override
    public Optional<Installation> findByExternalIdForUpdate(long externalInstallationId) {
        return one(Sql.query(em, "select " + COLUMNS + " from repo.installation "
                        + "where provider = ?1 and external_installation_id = ?2 for update")
                .setParameter(1, Installation.PROVIDER).setParameter(2, externalInstallationId).getResultList());
    }

    @Override
    public Optional<Installation> activeFor(long preferredInstallerAccountId) {
        return one(Sql.query(em, "select " + COLUMNS + " from repo.installation where provider = ?1 "
                        + "and status = 'ACTIVE' order by (installed_by_account_id = ?2) desc nulls last, "
                        + "updated_at desc limit 1")
                .setParameter(1, Installation.PROVIDER).setParameter(2, preferredInstallerAccountId)
                .getResultList());
    }

    @Override
    public void insert(Installation i) {
        OffsetDateTime now = OffsetDateTime.now();
        Sql.query(em, "insert into repo.installation (id, provider, external_installation_id, account_login, "
                        + "account_type, installed_by_account_id, organisation_id, status, created_at, updated_at) "
                        + "values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?9)")
                .setParameter(1, i.id()).setParameter(2, Installation.PROVIDER)
                .setParameter(3, i.externalInstallationId()).setParameter(4, i.accountLogin())
                .setParameter(5, i.accountType()).setParameter(6, i.installedByAccountId(), Long.class)
                .setParameter(7, i.organisationId(), UUID.class).setParameter(8, i.status().name())
                .setParameter(9, now).executeUpdate();
    }

    @Override
    public void update(Installation i) {
        Sql.query(em, "update repo.installation set account_login = ?2, account_type = ?3, organisation_id = ?4, "
                        + "status = ?5, updated_at = ?6 where id = ?1")
                .setParameter(1, i.id()).setParameter(2, i.accountLogin()).setParameter(3, i.accountType())
                .setParameter(4, i.organisationId(), UUID.class).setParameter(5, i.status().name())
                .setParameter(6, OffsetDateTime.now()).executeUpdate();
    }

    @Override
    public List<Installation> claimedBy(UUID organisationId, UUID after, int limit) {
        return all(Sql.query(em, "select " + COLUMNS + " from repo.installation "
                        + "where organisation_id = ?1 and status <> 'REMOVED' and id > ?2 order by id limit ?3")
                .setParameter(1, organisationId).setParameter(2, after == null ? NONE : after)
                .setParameter(3, limit).getResultList());
    }

    @Override
    public List<Installation> unclaimedInstalledBy(Set<Long> accountIds, UUID after, int limit) {
        return all(Sql.query(em, "select " + COLUMNS + " from repo.installation "
                        + "where organisation_id is null and status = 'ACTIVE' and installed_by_account_id in (?1) "
                        + "and id > ?2 order by id limit ?3")
                .setParameter(1, accountIds).setParameter(2, after == null ? NONE : after)
                .setParameter(3, limit).getResultList());
    }

    private static Optional<Installation> one(List<Object> rows) {
        return rows.stream().findFirst().map(r -> map((Object[]) r));
    }

    private static List<Installation> all(List<Object> rows) {
        return rows.stream().map(r -> map((Object[]) r)).toList();
    }

    private static Installation map(Object[] r) {
        return new Installation(Sql.uuid(r[0]), ((Number) r[1]).longValue(), (String) r[2], (String) r[3],
                Sql.longOrNull(r[4]), Sql.uuid(r[5]), InstallationStatus.valueOf((String) r[6]));
    }
}
