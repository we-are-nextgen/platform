package org.ngplatform.reward.api;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.smallrye.reactive.messaging.memory.InMemoryConnector;
import jakarta.persistence.EntityManager;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.awaitility.Awaitility.await;

/** Helpers shared by the API tests. */
final class TestSupport {

    private TestSupport() {
    }

    static long outboxCount(EntityManager em, String type, Object subject) {
        return QuarkusTransaction.requiringNew().call(() -> em
                .createQuery("select count(o) from OutboxMessage o where o.type = :type and o.subject = :subject",
                        Long.class)
                .setParameter("type", type).setParameter("subject", subject.toString()).getSingleResult());
    }

    static long outboxCount(EntityManager em, String type) {
        return QuarkusTransaction.requiringNew().call(() -> em
                .createQuery("select count(o) from OutboxMessage o where o.type = :type", Long.class)
                .setParameter("type", type).getSingleResult());
    }

    /** The newest outbox envelope of the type about the subject. */
    static String lastEvent(EntityManager em, String type, Object subject) {
        return QuarkusTransaction.requiringNew().call(() -> em
                .createQuery("select o.envelope from OutboxMessage o where o.type = :type and o.subject = :subject"
                        + " order by o.createdAt desc", String.class)
                .setParameter("type", type).setParameter("subject", subject.toString()).setMaxResults(1)
                .getSingleResult());
    }

    static long inboxCount(EntityManager em, String eventId) {
        return QuarkusTransaction.requiringNew().call(() -> em
                .createQuery("select count(i) from InboxMessage i where i.key.eventId = :id", Long.class)
                .setParameter("id", UUID.fromString(eventId)).getSingleResult());
    }

    /** A CloudEvents envelope as another service would publish it. */
    static String event(String id, String service, String type, String dataJson) {
        return """
                {"specversion":"1.0","id":"%s","source":"/platform/%s","type":"%s","time":"%s",
                 "datacontenttype":"application/json","data":%s}
                """.formatted(id, service, type, OffsetDateTime.now(), dataJson);
    }

    /** A single value from schema reward, read in its own transaction. */
    static Object value(EntityManager em, String sql, Object... params) {
        return QuarkusTransaction.requiringNew().call(() -> {
            var q = em.createNativeQuery(sql);
            for (int i = 0; i < params.length; i++) {
                q.setParameter(i + 1, params[i]);
            }
            List<?> rows = q.getResultList();
            return rows.isEmpty() ? null : rows.get(0);
        });
    }

    static long count(EntityManager em, String sql, Object... params) {
        Object v = value(em, sql, params);
        return v == null ? 0 : ((Number) v).longValue();
    }

    static void execute(EntityManager em, String sql, Object... params) {
        QuarkusTransaction.requiringNew().run(() -> {
            var q = em.createNativeQuery(sql);
            for (int i = 0; i < params.length; i++) {
                q.setParameter(i + 1, params[i]);
            }
            q.executeUpdate();
        });
    }

    /** Sends an event on the channel and waits until the inbox has handled it. */
    static String send(InMemoryConnector connector, EntityManager em, String channel, String service, String type,
                       String dataJson) {
        String id = UUID.randomUUID().toString();
        resend(connector, em, channel, event(id, service, type, dataJson), id);
        return id;
    }

    /** Sends an envelope again (replay) and waits until its ID is in the inbox. */
    static void resend(InMemoryConnector connector, EntityManager em, String channel, String envelope, String id) {
        connector.source(channel).send(envelope);
        await().atMost(Duration.ofSeconds(10)).pollInSameThread()
                .until(() -> inboxCount(em, id) == 1);
    }

    static String codes(String... valueExpiry) {
        StringBuilder sb = new StringBuilder("{\"codes\":[");
        for (int i = 0; i < valueExpiry.length; i += 2) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{\"value\":\"").append(valueExpiry[i]).append("\",\"expiresAt\":\"")
                    .append(valueExpiry[i + 1]).append("\"}");
        }
        return sb.append("]}").toString();
    }

    static String inDays(int days) {
        return OffsetDateTime.now().plusDays(days).withNano(0).toString();
    }
}
