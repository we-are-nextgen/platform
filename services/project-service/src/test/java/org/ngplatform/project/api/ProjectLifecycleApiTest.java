package org.ngplatform.project.api;

import io.quarkus.hibernate.orm.PersistenceUnit;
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
import org.ngplatform.platform.security.PersonContext;
import org.ngplatform.platform.security.PlatformIdentityAugmentor;
import org.ngplatform.platform.test.TestPeople;
import org.ngplatform.platform.test.TestPersonContexts;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The project state machine end to end (LLD 16 flow 1, 23.2): create, submit, fund, open, apply, accept, start,
 * sign off and complete. Each step runs as the person in its @TestSecurity; person contexts come from
 * TestPersonContexts (platform.person-context.source=test).
 */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ProjectLifecycleApiTest {

    static final UUID ORG = UUID.randomUUID();
    static final UUID KEY = UUID.randomUUID();
    static final PersonContext OWNER = TestPersonContexts.put(TestPeople.person().inOrganisation(ORG, "OWNER")
            .build("lc-owner"));
    static final PersonContext APPLICANT = TestPersonContexts.put(TestPeople.person().build("lc-applicant"));
    static final PersonContext OUTSIDER = TestPersonContexts.put(TestPeople.person().build("lc-outsider"));

    static String projectId;
    static String milestoneId;
    static String offerId;
    static String applicationId;

    @PersistenceUnit("project")
    EntityManager em;

    @Inject
    @Any
    InMemoryConnector connector;

    String base() {
        return "/api/v1/projects/" + projectId;
    }

    @Test
    @Order(1)
    @TestSecurity(user = "lc-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void ownerCreatesADraftAndCreateIsIdempotent() {
        Map<String, Object> body = TestSupport.newProject(ORG, "Accessible checkout");
        projectId = given().contentType(ContentType.JSON).header("Idempotency-Key", KEY).body(body)
                .when().post("/api/v1/projects").then().statusCode(201)
                .header("Location", startsWith("/api/v1/projects/"))
                .header("ETag", notNullValue())
                .body("status", is("DRAFT")).body("ownerId", is(OWNER.personId().toString()))
                .body("memberCount", is(1))
                .extract().path("id");
        given().contentType(ContentType.JSON).header("Idempotency-Key", KEY).body(body)
                .when().post("/api/v1/projects").then().body("id", is(projectId));
        // the owner is announced once, also when the create is retried
        assertEquals(1, TestSupport.outboxCount(em, "platform.project.member-added.v1", UUID.fromString(projectId)));
        given().when().get("/api/v1/me/projects").then().statusCode(200).body("items.id", hasItem(projectId));
    }

    @Test
    @Order(2)
    @TestSecurity(user = "lc-outsider", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void onlyOrganisationMembersCreateAndDraftsStayHidden() {
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(TestSupport.newProject(ORG, "Not my organisation"))
                .when().post("/api/v1/projects").then().statusCode(403).body("code", is("FORBIDDEN"));
        given().when().get(base()).then().statusCode(404).body("code", is("PROJECT_NOT_FOUND"));
        given().when().post(base() + "/submit").then().statusCode(404);
    }

    @Test
    @Order(3)
    void visitorsDoNotSeeDrafts() {
        given().when().get(base()).then().statusCode(404);
    }

    @Test
    @Order(4)
    @TestSecurity(user = "lc-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void submitNeedsAMilestoneAndARewardOffer() {
        given().when().post(base() + "/submit").then().statusCode(409).body("code", is("PROJECT_INCOMPLETE"));
        milestoneId = given().contentType(ContentType.JSON)
                .body(Map.of("title", "First release", "weight", 2))
                .when().post(base() + "/milestones").then().statusCode(201)
                .body("status", is("PLANNED")).body("position", is(1)).extract().path("id");
        offerId = given().contentType(ContentType.JSON)
                .body(Map.of("type", "TRAINING", "funderOrganisationId", ORG.toString(), "quantity", 2))
                .when().post(base() + "/reward-offers").then().statusCode(201)
                .body("status", is("OFFERED")).extract().path("id");
        assertEquals(1, TestSupport.outboxCount(em, "platform.project.reward-offer-added.v1",
                UUID.fromString(projectId)));
        // an offer removed before submission is announced too
        String dropped = given().contentType(ContentType.JSON)
                .body(Map.of("type", "VOUCHER", "funderOrganisationId", ORG.toString(), "quantity", 1,
                        "milestoneId", milestoneId))
                .when().post(base() + "/reward-offers").then().statusCode(201).extract().path("id");
        given().when().delete(base() + "/reward-offers/" + dropped).then().statusCode(204);
        assertEquals(2, TestSupport.outboxCount(em, "platform.project.reward-offer-added.v1",
                UUID.fromString(projectId)));
        assertEquals(1, TestSupport.outboxCount(em, "platform.project.reward-offer-removed.v1",
                UUID.fromString(projectId)));
        String etag = given().when().get(base()).then().statusCode(200).extract().header("ETag");
        given().contentType(ContentType.JSON).header("If-Match", "\"999\"").body(Map.of("description", "x"))
                .when().patch(base()).then().statusCode(412);
        given().contentType(ContentType.JSON).body(Map.of("description", "x"))
                .when().patch(base()).then().statusCode(428);
        given().contentType(ContentType.JSON).header("If-Match", etag)
                .body(Map.of("description", "Checkout that works with a screen reader"))
                .when().patch(base()).then().statusCode(200)
                .body("description", is("Checkout that works with a screen reader"));
        given().when().post(base() + "/submit").then().statusCode(200).body("status", is("IN_REVIEW"));
        assertEquals(1, TestSupport.outboxCount(em, "platform.project.state-changed.v1", UUID.fromString(projectId)));
    }

    @Test
    @Order(5)
    @TestSecurity(user = "lc-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void ownersCannotOpenTheirOwnProject() {
        given().when().post(base() + "/open").then().statusCode(403);
    }

    @Test
    @Order(6)
    @TestSecurity(user = "lc-moderator", roles = "moderator", augmentors = PlatformIdentityAugmentor.class)
    void moderatorOpensOnlyWhenFunded() {
        given().when().get(base()).then().statusCode(200).body("status", is("IN_REVIEW"));
        given().when().post(base() + "/open").then().statusCode(409).body("code", is("PROJECT_NOT_FUNDED"));
        connector.source("project-reward-events").send(TestSupport.event("reward-service", "platform.reward.committed.v1", """
                {"commitmentId":"%s","projectId":"%s","rewardOfferId":"%s","funderOrganisationId":"%s","quantity":2}
                """.formatted(UUID.randomUUID(), projectId, offerId, ORG)));
        await().atMost(Duration.ofSeconds(10)).pollInSameThread().untilAsserted(() -> given().when().get(base()).then()
                .body("rewardOffers[0].status", is("COMMITTED")));
        given().when().post(base() + "/open").then().statusCode(200).body("status", is("OPEN"));
        assertEquals(1, TestSupport.outboxCount(em, "platform.project.opened.v1", UUID.fromString(projectId)));
    }

    @Test
    @Order(7)
    void visitorsFindOpenProjects() {
        given().when().get(base()).then().statusCode(200).body("status", is("OPEN"));
        given().queryParam("q", "ACCESSIBLE").when().get("/api/v1/projects").then().statusCode(200)
                .body("items.id", hasItem(projectId));
        given().queryParam("status", "DRAFT").when().get("/api/v1/projects").then().statusCode(400);
    }

    @Test
    @Order(8)
    @TestSecurity(user = "lc-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void offersAreFixedOnceOpenAndStartNeedsAMember() {
        given().when().delete(base() + "/reward-offers/" + offerId).then().statusCode(409)
                .body("code", is("INVALID_PROJECT_STATE"));
        given().when().post(base() + "/start").then().statusCode(409).body("code", is("INVALID_PROJECT_STATE"));
    }

    @Test
    @Order(9)
    @TestSecurity(user = "lc-applicant", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void contributorApplies() {
        Map<String, Object> body = Map.of("motivation", "I build accessible front ends every day.",
                "skillIds", java.util.List.of());
        applicationId = given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID()).body(body)
                .when().post(base() + "/applications").then().statusCode(201)
                .body("status", is("SUBMITTED")).extract().path("id");
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID()).body(body)
                .when().post(base() + "/applications").then().statusCode(409).body("code", is("APPLICATION_EXISTS"));
        given().when().get(base() + "/applications").then().statusCode(403);
        given().when().get("/api/v1/me/applications").then().statusCode(200).body("items.id", hasItem(applicationId));
    }

    @Test
    @Order(10)
    @TestSecurity(user = "lc-outsider", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void othersCannotWithdrawSomeoneElsesApplication() {
        given().when().post(base() + "/applications/" + applicationId + "/withdraw").then().statusCode(404);
    }

    @Test
    @Order(11)
    @TestSecurity(user = "lc-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void ownerAcceptsStartsSignsOffAndCompletes() {
        given().when().get(base() + "/applications").then().statusCode(200).body("items[0].id", is(applicationId));
        given().contentType(ContentType.JSON).body(Map.of("reason", "Welcome aboard"))
                .when().post(base() + "/applications/" + applicationId + "/accept").then().statusCode(200)
                .body("status", is("ACCEPTED"));
        given().when().get(base() + "/members").then().statusCode(200)
                .body("items.personId", hasItem(APPLICANT.personId().toString()));
        // the owner at creation, then the applicant
        assertEquals(2, TestSupport.outboxCount(em, "platform.project.member-added.v1", UUID.fromString(projectId)));

        given().when().post(base() + "/milestones/" + milestoneId + "/sign-off").then().statusCode(409);
        given().when().post(base() + "/start").then().statusCode(200).body("status", is("IN_PROGRESS"));
        given().contentType(ContentType.JSON).body(Map.of("reason", "Team holiday"))
                .when().post(base() + "/pause").then().statusCode(200).body("pauseReason", is("Team holiday"));
        given().when().post(base() + "/resume").then().statusCode(200).body("status", is("IN_PROGRESS"));
        given().when().post(base() + "/complete").then().statusCode(409).body("code", is("MILESTONES_OPEN"));
        given().when().post(base() + "/milestones/" + milestoneId + "/sign-off").then().statusCode(200)
                .body("status", is("SIGNED_OFF")).body("signedOffBy", is(OWNER.personId().toString()));
        assertEquals(1, TestSupport.outboxCount(em, "platform.project.milestone-signed-off.v1",
                UUID.fromString(projectId)));
        given().when().post(base() + "/complete").then().statusCode(200).body("status", is("COMPLETED"));
    }

    @Test
    @Order(12)
    @TestSecurity(user = "lc-applicant", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void membersSeeTheTeam() {
        given().when().get(base() + "/members").then().statusCode(200).body("items.size()", is(2));
        given().when().get("/api/v1/me/projects").then().statusCode(200).body("items.id", hasItem(projectId));
    }

    @Test
    @Order(13)
    void stateChangesWerePublished() {
        // submit, open, start, pause, resume, complete
        assertEquals(6, TestSupport.outboxCount(em, "platform.project.state-changed.v1", UUID.fromString(projectId)));
        await().atMost(Duration.ofSeconds(10)).until(() ->
                !connector.sink("project-events-out").received().isEmpty());
    }
}
