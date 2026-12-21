package org.ngplatform.deploy.core;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.arc.All;
import io.quarkus.hibernate.orm.PersistenceUnit;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.restassured.http.ContentType;
import io.smallrye.reactive.messaging.memory.InMemoryConnector;
import jakarta.enterprise.inject.Any;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.security.PlatformIdentityAugmentor;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * profile-service and project-service run in one process and stay apart: each writes to its own schema, publishes
 * under its own name on its own channel, handles its own copy of a shared event, and keeps its routes and titles.
 */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CoreAppTest {

    static String orgId;
    static String projectId;

    @PersistenceUnit("profile")
    EntityManager profile;

    @PersistenceUnit("project")
    EntityManager project;

    @Inject
    @Any
    InMemoryConnector connector;

    @Inject
    @All
    List<Outbox> outboxes;

    @Inject
    ObjectMapper json;

    @Test
    @Order(1)
    void startsWithBothModules() {
        given().when().get("/q/health/ready").then().statusCode(200).body("status", is("UP"));
        assertEquals(List.of("profile", "project"), outboxes.stream().map(Outbox::context).sorted().toList());
    }

    @Test
    @Order(2)
    @TestSecurity(user = "core-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void registersThroughProfile() {
        given().when().get("/api/v1/me").then().statusCode(200);
        orgId = given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(Map.of("name", "Core Labs", "type", "STARTUP", "country", "NL"))
                .when().post("/api/v1/organisations").then().statusCode(201).extract().path("id");
    }

    /** The organisation role comes from profile's tables through the person context, without a REST call. */
    @Test
    @Order(3)
    @TestSecurity(user = "core-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void createsAProjectWithTheRoleHeldInProfile() {
        projectId = given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(Map.of("organisationId", orgId, "title", "Grouped deployment",
                        "summary", "A project summary that is long enough to pass validation",
                        "skillIds", List.of(UUID.randomUUID().toString()), "capacity", 3))
                .when().post("/api/v1/projects").then().statusCode(201).extract().path("id");
    }

    /** Both modules have resources under /api/v1/me. */
    @Test
    @Order(4)
    @TestSecurity(user = "core-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void bothModulesServeTheirPartOfMe() {
        given().when().get("/api/v1/me/organisations").then().statusCode(200).body("items", hasSize(1));
        given().when().get("/api/v1/me/blocks").then().statusCode(200);
        given().when().get("/api/v1/me/projects").then().statusCode(200).body("items", hasSize(1));
        given().when().get("/api/v1/me/applications").then().statusCode(200);
    }

    @Test
    @Order(5)
    @TestSecurity(user = "core-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void errorTitlesOfBothModules() {
        given().when().get("/api/v1/projects/" + UUID.randomUUID()).then().statusCode(404)
                .body("code", is("PROJECT_NOT_FOUND"))
                .body("title", is("No project with this ID, or it is not visible to the caller"));
        given().when().get("/api/v1/people/" + UUID.randomUUID()).then().statusCode(404)
                .body("code", is("PROFILE_NOT_FOUND"))
                .body("title", is("No person with this ID, or the profile is not public"));
    }

    /**
     * The same SanctionApplied reaches both modules' queues: each records it in its own inbox, and
     * neither blocks the other. Everything published so far left through its own module's channel.
     */
    @Test
    @Order(6)
    void eventsAreStoredSentAndHandledPerModule() {
        UUID eventId = UUID.randomUUID();
        String sanction = """
                {"specversion":"1.0","id":"%s","source":"/platform/trust-safety-service",
                 "type":"platform.trust-safety.sanction-applied.v1","time":"%s","datacontenttype":"application/json",
                 "data":{"sanctionId":"%s","subjectType":"PROJECT","subjectId":"%s","type":"PROJECT_SUSPENSION",
                         "reason":"Check"}}
                """.formatted(eventId, OffsetDateTime.now(), UUID.randomUUID(), projectId);
        connector.source("profile-trust-safety-events").send(sanction);
        connector.source("project-trust-safety-events").send(sanction);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertEquals(List.of("profile.trust-safety"), consumers(profile, eventId));
            assertEquals(List.of("project.trust-safety"), consumers(project, eventId));
        });

        outboxes.forEach(o -> QuarkusTransaction.requiringNew().run(() ->
                o.publish("ModuleChecked", projectId, Map.of("module", o.context()))));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertEquals(0, unsent(profile) + unsent(project));
            assertOnly("profile");
            assertOnly("project");
        });
        assertEquals(0, foreign(profile, "profile"));
        assertEquals(0, foreign(project, "project"));
    }

    private void assertOnly(String context) {
        List<JsonNode> sent = connector.sink(context + "-events-out").received().stream().map(m -> {
            try {
                return json.readTree(m.getPayload().toString());
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }).toList();
        assertTrue(!sent.isEmpty());
        assertTrue(sent.stream().allMatch(e -> e.path("type").asText().startsWith("platform." + context + ".")
                && e.path("source").asText().equals("/platform/" + context + "-service")));
    }

    private static List<?> consumers(EntityManager em, UUID eventId) {
        return tx(() -> em.createQuery("select i.key.consumer from InboxMessage i where i.key.eventId = :id")
                .setParameter("id", eventId).getResultList());
    }

    private static long unsent(EntityManager em) {
        return tx(() -> em.createQuery("select count(o) from OutboxMessage o where o.publishedAt is null", Long.class)
                .getSingleResult());
    }

    private static long foreign(EntityManager em, String context) {
        return tx(() -> em.createQuery("select count(o) from OutboxMessage o where o.type not like :own", Long.class)
                .setParameter("own", "platform." + context + ".%").getSingleResult());
    }

    private static <T> T tx(Callable<T> query) {
        return QuarkusTransaction.requiringNew().call(query);
    }
}
