package org.ngplatform.repo.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.repo.application.port.EvidenceRecords;
import org.ngplatform.repo.domain.EvidenceFact;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** evidence_record (LLD 23.5), in native SQL. */
@ApplicationScoped
public class JpaEvidenceRecords implements EvidenceRecords {

    private final EntityManager em;

    @Inject
    public JpaEvidenceRecords(@PersistenceUnit("repo") EntityManager em) {
        this.em = em;
    }

    @Override
    public Optional<String> contentHash(UUID linkedRepositoryId, EvidenceFact fact) {
        return Sql.query(em, "select content_hash from repo.evidence_record where linked_repository_id = ?1 "
                        + "and kind = ?2 and external_id = ?3")
                .setParameter(1, linkedRepositoryId).setParameter(2, fact.kind().name())
                .setParameter(3, fact.externalId()).getResultList().stream().findFirst().map(String.class::cast);
    }

    @Override
    public void save(UUID linkedRepositoryId, EvidenceFact fact, OffsetDateTime fetchedAt) {
        if (!fact.available()) {
            throw new IllegalArgumentException("UNAVAILABLE facts are not kept");
        }
        Sql.query(em, "insert into repo.evidence_record (id, linked_repository_id, kind, external_id, "
                        + "author_account_id, author_login, state, url, content_hash, fetched_at) "
                        + "values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10) "
                        + "on conflict (linked_repository_id, kind, external_id) do update set "
                        + "author_account_id = excluded.author_account_id, author_login = excluded.author_login, "
                        + "state = excluded.state, url = excluded.url, content_hash = excluded.content_hash, "
                        + "fetched_at = excluded.fetched_at")
                .setParameter(1, Ids.newId()).setParameter(2, linkedRepositoryId)
                .setParameter(3, fact.kind().name()).setParameter(4, fact.externalId())
                .setParameter(5, fact.authorAccountId(), Long.class).setParameter(6, fact.authorLogin(), String.class)
                .setParameter(7, fact.state().name()).setParameter(8, fact.url())
                .setParameter(9, fact.contentHash()).setParameter(10, fetchedAt).executeUpdate();
    }
}
