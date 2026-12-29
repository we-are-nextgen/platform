package org.ngplatform.skill.api;

import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.persistence.EntityManager;

import java.time.OffsetDateTime;
import java.util.UUID;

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
}
