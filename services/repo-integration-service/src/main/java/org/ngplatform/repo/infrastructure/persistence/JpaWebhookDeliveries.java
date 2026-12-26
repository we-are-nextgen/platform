package org.ngplatform.repo.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.repo.application.port.WebhookDeliveries;
import org.ngplatform.repo.domain.WebhookOutcome;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/** webhook_delivery table (LLD 23.5): the delivery ID is the key, so a GitHub retry is stored once. */
@ApplicationScoped
public class JpaWebhookDeliveries implements WebhookDeliveries {

    private final EntityManager em;

    @Inject
    public JpaWebhookDeliveries(@PersistenceUnit("repo") EntityManager em) {
        this.em = em;
    }

    @Override
    public boolean store(String deliveryId, String event, String action, String payload, OffsetDateTime receivedAt) {
        return Sql.query(em, "insert into repo.webhook_delivery (delivery_id, event, action, payload, received_at) "
                        + "values (?1, ?2, ?3, cast(?4 as jsonb), ?5) on conflict (delivery_id) do nothing")
                .setParameter(1, deliveryId).setParameter(2, event).setParameter(3, action, String.class)
                .setParameter(4, payload).setParameter(5, receivedAt).executeUpdate() == 1;
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<String> due(OffsetDateTime now, int limit) {
        return (List<String>) (List<?>) Sql.query(em, "select delivery_id from repo.webhook_delivery "
                        + "where processed_at is null and (next_attempt_at is null or next_attempt_at <= ?1) "
                        + "order by received_at limit ?2")
                .setParameter(1, now).setParameter(2, limit).getResultList();
    }

    @Override
    public Optional<Delivery> lock(String deliveryId) {
        List<Object> rows = Sql.query(em, "select delivery_id, event, action, cast(payload as text), attempts "
                        + "from repo.webhook_delivery where delivery_id = ?1 and processed_at is null "
                        + "for update skip locked")
                .setParameter(1, deliveryId).getResultList();
        return rows.stream().findFirst().map(o -> {
            Object[] r = (Object[]) o;
            return new Delivery((String) r[0], (String) r[1], (String) r[2], (String) r[3],
                    ((Number) r[4]).intValue());
        });
    }

    @Override
    public void finish(String deliveryId, WebhookOutcome outcome, OffsetDateTime at) {
        Sql.query(em, "update repo.webhook_delivery set processed_at = ?2, outcome = ?3 where delivery_id = ?1")
                .setParameter(1, deliveryId).setParameter(2, at).setParameter(3, outcome.name()).executeUpdate();
    }

    @Override
    public void retryLater(String deliveryId, String error, OffsetDateTime nextAttemptAt) {
        Sql.query(em, "update repo.webhook_delivery set attempts = attempts + 1, last_error = ?2, "
                        + "next_attempt_at = ?3 where delivery_id = ?1")
                .setParameter(1, deliveryId).setParameter(2, error).setParameter(3, nextAttemptAt).executeUpdate();
    }

    @Override
    public int dropPayloadsBefore(OffsetDateTime before) {
        return Sql.query(em, "update repo.webhook_delivery set payload = null "
                        + "where payload is not null and received_at < ?1")
                .setParameter(1, before).executeUpdate();
    }
}
