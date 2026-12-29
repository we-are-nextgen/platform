package org.ngplatform.trustsafety.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import org.ngplatform.trustsafety.application.port.IdempotencyStore;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/** Idempotency-Key results, kept 24 hours (LLD 2). */
@ApplicationScoped
public class JpaIdempotencyStore implements IdempotencyStore {

    static final Duration RETENTION = Duration.ofHours(24);

    private final EntityManager em;
    private final Clock clock;

    @Inject
    public JpaIdempotencyStore(@PersistenceUnit("trust-safety") EntityManager em, Clock clock) {
        this.em = em;
        this.clock = clock;
    }

    @Override
    public Optional<UUID> find(UUID key, String operation, String caller) {
        return Sql.query(em, "select result_id from trust_safety.idempotency_key where id = ?1 and created_at > ?2")
                .setParameter(1, id(key, operation, caller))
                .setParameter(2, OffsetDateTime.now(clock).minus(RETENTION)).getResultList().stream().findFirst()
                .map(Sql::uuid);
    }

    @Override
    public void remember(UUID key, String operation, String caller, UUID resultId) {
        Sql.query(em, """
                insert into trust_safety.idempotency_key (id, result_id, created_at) values (?1, ?2, ?3)
                on conflict (id) do update set result_id = excluded.result_id, created_at = excluded.created_at
                """).setParameter(1, id(key, operation, caller)).setParameter(2, resultId)
                .setParameter(3, OffsetDateTime.now(clock)).executeUpdate();
    }

    @Scheduled(cron = "0 27 * * * ?")
    @Transactional
    void cleanUp() {
        Sql.query(em, "delete from trust_safety.idempotency_key where created_at < ?1")
                .setParameter(1, OffsetDateTime.now(clock).minus(RETENTION)).executeUpdate();
    }

    private static String id(UUID key, String operation, String caller) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest((key + "|" + operation + "|" + caller).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
