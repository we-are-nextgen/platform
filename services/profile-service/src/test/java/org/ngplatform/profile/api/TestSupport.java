package org.ngplatform.profile.api;

import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.persistence.EntityManager;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Helpers shared by the API tests. */
final class TestSupport {

    private TestSupport() {
    }

    static long outboxCount(EntityManager em, String type) {
        return QuarkusTransaction.requiringNew().call(() -> em
                .createQuery("select count(o) from OutboxMessage o where o.type = :type", Long.class)
                .setParameter("type", type).getSingleResult());
    }

    static long outboxCount(EntityManager em, String type, UUID subject) {
        return QuarkusTransaction.requiringNew().call(() -> em
                .createQuery("select count(o) from OutboxMessage o where o.type = :type and o.subject = :subject",
                        Long.class)
                .setParameter("type", type).setParameter("subject", subject.toString()).getSingleResult());
    }

    /** A CloudEvents envelope as trust-safety-service would publish it. */
    static String trustSafetyEvent(String eventKebab, String dataJson) {
        return """
                {"specversion":"1.0","id":"%s","source":"/platform/trust-safety-service",
                 "type":"platform.trust-safety.%s.v1","time":"%s","datacontenttype":"application/json",
                 "data":%s}
                """.formatted(UUID.randomUUID(), eventKebab, OffsetDateTime.now(), dataJson);
    }
}
