package org.ngplatform.contribution.infrastructure.persistence;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.contribution.application.port.IdempotencyStore;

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

    private final IdempotencyKeyEntities store;
    private final Clock clock;

    @Inject
    public JpaIdempotencyStore(IdempotencyKeyEntities store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    @Override
    public Optional<UUID> find(UUID key, String operation, String caller) {
        OffsetDateTime limit = OffsetDateTime.now(clock).minus(RETENTION);
        return store.findByIdOptional(id(key, operation, caller))
                .filter(e -> e.createdAt.isAfter(limit))
                .map(e -> e.resultId);
    }

    @Override
    public void remember(UUID key, String operation, String caller, UUID resultId) {
        IdempotencyKeyEntity e = new IdempotencyKeyEntity();
        e.id = id(key, operation, caller);
        e.resultId = resultId;
        e.createdAt = OffsetDateTime.now(clock);
        store.persist(e);
    }

    @Scheduled(cron = "0 23 * * * ?")
    @Transactional
    void cleanUp() {
        store.delete("createdAt < ?1", OffsetDateTime.now(clock).minus(RETENTION));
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
