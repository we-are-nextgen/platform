package org.ngplatform.repo.api;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.restassured.response.ValidatableResponse;
import jakarta.persistence.EntityManager;
import org.ngplatform.repo.domain.WebhookSignature;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static io.restassured.RestAssured.given;

/** Helpers shared by the API tests. */
final class TestSupport {

    /** The secret in application.properties for the test profile. */
    static final byte[] SECRET = "test-webhook-secret-not-for-production".getBytes(StandardCharsets.UTF_8);

    private TestSupport() {
    }

    /** A GitHub ID no other test class uses. */
    static long githubId() {
        return ThreadLocalRandom.current().nextLong(1_000_000L, Long.MAX_VALUE / 2);
    }

    /** Posts a webhook signed like GitHub signs it. */
    static ValidatableResponse webhook(String event, String deliveryId, String body) {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        return given().contentType("application/json").body(bytes)
                .header("X-GitHub-Event", event).header("X-GitHub-Delivery", deliveryId)
                .header("X-Hub-Signature-256", WebhookSignature.sign(SECRET, bytes))
                .when().post("/webhooks/github").then();
    }

    static String installation(String action, long installationId, String login, long senderId) {
        return """
                {"action":"%s","installation":{"id":%d,"account":{"login":"%s","id":9,"type":"Organization"}},
                 "sender":{"login":"someone","id":%d}}""".formatted(action, installationId, login, senderId);
    }

    static Object scalar(EntityManager em, String sql, Object... params) {
        return QuarkusTransaction.requiringNew().call(() -> {
            var q = em.createNativeQuery(sql);
            for (int i = 0; i < params.length; i++) {
                q.setParameter(i + 1, params[i]);
            }
            var rows = q.getResultList();
            return rows.isEmpty() ? null : rows.get(0);
        });
    }

    static long outboxCount(EntityManager em, String type, UUID subject) {
        return QuarkusTransaction.requiringNew().call(() -> em
                .createQuery("select count(o) from OutboxMessage o where o.type = :type and o.subject = :subject",
                        Long.class)
                .setParameter("type", type).setParameter("subject", subject.toString()).getSingleResult());
    }

    /** A CloudEvents envelope as another service would publish it. */
    static String event(String id, String service, String type, OffsetDateTime time, String dataJson) {
        return """
                {"specversion":"1.0","id":"%s","source":"/platform/%s","type":"%s","time":"%s",
                 "datacontenttype":"application/json","data":%s}
                """.formatted(id, service, type, time, dataJson);
    }
}
