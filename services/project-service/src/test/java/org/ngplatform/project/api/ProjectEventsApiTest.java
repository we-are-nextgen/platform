package org.ngplatform.project.api;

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
import org.ngplatform.platform.security.PlatformIdentityAugmentor;
import org.ngplatform.platform.test.TestPeople;
import org.ngplatform.platform.test.TestPersonContexts;
import org.ngplatform.project.application.InactivityJob;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Moderator return, the consumers (reward, profile, trust-safety, contribution) and the inactivity job.
 * Events arrive on the in-memory channels and are handled once through the inbox.
 */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ProjectEventsApiTest {

    static final UUID ORG = UUID.randomUUID();
    static final UUID UNVETTED_ORG = UUID.randomUUID();

    static {
        TestPersonContexts.put(TestPeople.person().inOrganisation(ORG, "MEMBER")
                .inOrganisation(UNVETTED_ORG, "OWNER", false).build("ev-owner"));
    }

    static String projectId;
    static String offerId;

    @Inject
    EntityManager em;

    @Inject
    @Any
    InMemoryConnector connector;

    @Inject
    InactivityJob job;

    String base() {
        return "/api/v1/projects/" + projectId;
    }

    @Test
    @Order(1)
    @TestSecurity(user = "ev-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void unvettedOrganisationsCannotSubmit() {
        String draft = given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(TestSupport.newProject(UNVETTED_ORG, "Unvetted idea")).when().post("/api/v1/projects")
                .then().statusCode(201).extract().path("id");
        given().contentType(ContentType.JSON).body(Map.of("title", "Plan"))
                .when().post("/api/v1/projects/" + draft + "/milestones").then().statusCode(201);
        given().contentType(ContentType.JSON)
                .body(Map.of("type", "VOUCHER", "funderOrganisationId", UNVETTED_ORG.toString(), "quantity", 1))
                .when().post("/api/v1/projects/" + draft + "/reward-offers").then().statusCode(201);
        given().when().post("/api/v1/projects/" + draft + "/submit").then().statusCode(409)
                .body("code", is("ORGANISATION_NOT_VETTED"));
    }

    @Test
    @Order(2)
    @TestSecurity(user = "ev-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void memberOfAVettedOrganisationSubmits() {
        projectId = given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(TestSupport.newProject(ORG, "Observability starter kit")).when().post("/api/v1/projects")
                .then().statusCode(201).extract().path("id");
        given().contentType(ContentType.JSON).body(Map.of("title", "Dashboards"))
                .when().post(base() + "/milestones").then().statusCode(201);
        offerId = given().contentType(ContentType.JSON)
                .body(Map.of("type", "EVENT", "funderOrganisationId", ORG.toString(), "quantity", 1))
                .when().post(base() + "/reward-offers").then().statusCode(201).extract().path("id");
        given().when().post(base() + "/submit").then().statusCode(200).body("status", is("IN_REVIEW"));
    }

    @Test
    @Order(3)
    @TestSecurity(user = "ev-moderator", roles = "moderator", augmentors = PlatformIdentityAugmentor.class)
    void moderatorReturnsWithReasons() {
        given().contentType(ContentType.JSON).body(Map.of("reasons", "Describe what the dashboards cover."))
                .when().post(base() + "/return").then().statusCode(200).body("status", is("DRAFT"));
        long notes = QuarkusTransaction.requiringNew().call(() -> ((Number) em.createNativeQuery(
                "select count(*) from project.review_note where project_id = ?1").setParameter(1, UUID.fromString(projectId))
                .getSingleResult()).longValue());
        assertEquals(1, notes);
    }

    @Test
    @Order(4)
    @TestSecurity(user = "ev-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void ownerResubmits() {
        given().when().post(base() + "/submit").then().statusCode(200).body("status", is("IN_REVIEW"));
    }

    @Test
    @Order(5)
    @TestSecurity(user = "ev-moderator", roles = "moderator", augmentors = PlatformIdentityAugmentor.class)
    void rewardCommittedOnceThenOpen() {
        String committed = TestSupport.event("reward-service", "platform.reward.committed.v1", """
                {"commitmentId":"%s","projectId":"%s","rewardOfferId":"%s","funderOrganisationId":"%s","quantity":1}
                """.formatted(UUID.randomUUID(), projectId, offerId, ORG));
        connector.source("reward-events").send(committed);
        connector.source("reward-events").send(committed);
        await().atMost(Duration.ofSeconds(10)).pollInSameThread().untilAsserted(() -> given().when().get(base())
                .then().body("rewardOffers[0].status", is("COMMITTED")));
        given().when().post(base() + "/open").then().statusCode(200).body("status", is("OPEN"));
    }

    @Test
    @Order(6)
    void organisationNamesComeFromOrganisationChanged() {
        connector.source("profile-events").send(TestSupport.event("profile-service",
                "platform.profile.organisation-changed.v1", """
                        {"organisationId":"%s","name":"Acme Labs","type":"STARTUP","status":"VETTED"}
                        """.formatted(ORG)));
        await().atMost(Duration.ofSeconds(10)).until(() -> QuarkusTransaction.requiringNew().call(() ->
                ((Number) em.createNativeQuery("select count(*) from project.organisation where id = ?1")
                        .setParameter(1, ORG).getSingleResult()).longValue()) == 1);
        given().queryParam("q", "observability").when().get("/api/v1/projects").then().statusCode(200)
                .body("items.organisationName", hasItem("Acme Labs"))
                .body("items.rewardTypes.flatten()", hasItem("EVENT"));
    }

    @Test
    @Order(7)
    @TestSecurity(user = "ev-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void suspensionPausesAndTheOwnerCannotResume() {
        connector.source("trust-safety-events").send(TestSupport.event("trust-safety-service",
                "platform.trust-safety.sanction-applied.v1", """
                        {"sanctionId":"%s","subjectType":"PROJECT","subjectId":"%s","type":"PROJECT_SUSPENSION",
                         "reason":"Misleading reward description"}
                        """.formatted(UUID.randomUUID(), projectId)));
        await().atMost(Duration.ofSeconds(10)).pollInSameThread().untilAsserted(() -> given().when().get(base())
                .then().body("status", is("PAUSED")));
        given().when().post(base() + "/resume").then().statusCode(409).body("code", is("INVALID_PROJECT_STATE"));
    }

    @Test
    @Order(8)
    void inactivityWarnsResetsOnActivityAndAbandons() {
        UUID id = UUID.fromString(projectId);
        TestSupport.sql(em, "update project.project set last_activity_at = now() - interval '50 days' where id = ?1", id);
        job.run();
        assertNotNull(warnedAt(id));

        connector.source("contribution-events").send(TestSupport.event("contribution-service",
                "platform.contribution.submitted.v1", """
                        {"contributionId":"%s","contributorId":"%s","projectId":"%s","type":"CODE","versionNumber":1,
                         "skillIds":[],"evidence":[]}
                        """.formatted(UUID.randomUUID(), UUID.randomUUID(), projectId)));
        await().atMost(Duration.ofSeconds(10)).until(() -> warnedAt(id) == null);

        TestSupport.sql(em, "update project.project set last_activity_at = now() - interval '61 days' where id = ?1", id);
        job.run();
        assertEquals("PAUSED", status(id));
        job.run();
        assertEquals("ABANDONED", status(id));
    }

    private Object warnedAt(UUID id) {
        return QuarkusTransaction.requiringNew().call(() -> em.createNativeQuery(
                "select inactivity_warned_at from project.project where id = ?1").setParameter(1, id).getSingleResult());
    }

    private String status(UUID id) {
        return QuarkusTransaction.requiringNew().call(() -> (String) em.createNativeQuery(
                "select status from project.project where id = ?1").setParameter(1, id).getSingleResult());
    }
}
