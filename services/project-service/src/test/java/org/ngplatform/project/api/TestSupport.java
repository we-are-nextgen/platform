package org.ngplatform.project.api;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.restassured.http.ContentType;
import jakarta.persistence.EntityManager;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;

/** Helpers shared by the API tests. */
final class TestSupport {

    private TestSupport() {
    }

    static long outboxCount(EntityManager em, String type, UUID subject) {
        return QuarkusTransaction.requiringNew().call(() -> em
                .createQuery("select count(o) from OutboxMessage o where o.type = :type and o.subject = :subject",
                        Long.class)
                .setParameter("type", type).setParameter("subject", subject.toString()).getSingleResult());
    }

    /** A CloudEvents envelope as another service would publish it. */
    static String event(String service, String type, String dataJson) {
        return """
                {"specversion":"1.0","id":"%s","source":"/platform/%s","type":"%s","time":"%s",
                 "datacontenttype":"application/json","data":%s}
                """.formatted(UUID.randomUUID(), service, type, OffsetDateTime.now(), dataJson);
    }

    static Map<String, Object> newProject(UUID organisationId, String title) {
        return Map.of("organisationId", organisationId.toString(), "title", title,
                "summary", "A project summary that is long enough to pass validation",
                "skillIds", java.util.List.of(UUID.randomUUID().toString()), "capacity", 3,
                "paymentTerms", "One training voucher per signed-off milestone");
    }

    /** Runs a statement in its own transaction (test set-up only). */
    static void sql(EntityManager em, String statement, Object... params) {
        QuarkusTransaction.requiringNew().run(() -> {
            var q = em.createNativeQuery(statement);
            for (int i = 0; i < params.length; i++) {
                q.setParameter(i + 1, params[i]);
            }
            q.executeUpdate();
        });
    }

    static String post(String path, Object body, int status) {
        var req = given().contentType(ContentType.JSON);
        if (body != null) {
            req = req.body(body);
        }
        return req.when().post(path).then().statusCode(status).extract().asString();
    }
}
