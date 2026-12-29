package org.ngplatform.trustsafety.api;

import io.quarkus.hibernate.orm.PersistenceUnit;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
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
import org.ngplatform.trustsafety.infrastructure.messaging.TrustSafetyEventConsumer;

import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Events open cases in the one queue (OrganisationRegistered, ContributionDisputed, RewardProblemReported,
 * IntegrityFlagRaised), each once; moderators assign, note and resolve them, which publishes OrganisationVetted,
 * DisputeResolved and CaseResolved.
 */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CaseFlowReplayTest {

    static final PersonContext MODERATOR = TestPersonContexts.put(TestPeople.person().build("cf-moderator"));
    static final PersonContext MEMBER = TestPersonContexts.put(TestPeople.person().build("cf-member"));
    static final UUID ORG = UUID.randomUUID();
    static final UUID CONTRIBUTION = UUID.randomUUID();
    static final UUID DISPUTE = UUID.randomUUID();
    static final UUID REWARD = UUID.randomUUID();

    static UUID vettingCase;

    @PersistenceUnit("trust-safety")
    EntityManager em;

    @Inject
    @Any
    InMemoryConnector connector;

    String send(String channel, String service, String type, String data) {
        return TestSupport.send(connector, em, channel, service, type, data);
    }

    @Test
    @Order(1)
    void organisationRegisteredOpensOneVettingCase() {
        String id = UUID.randomUUID().toString();
        String envelope = TestSupport.event(id, "profile-service", "platform.profile.organisation-registered.v1", """
                {"organisationId":"%s","name":"Acme Labs","type":"STARTUP","registeredBy":"%s"}
                """.formatted(ORG, UUID.randomUUID()));
        TestSupport.resend(connector, em, TrustSafetyEventConsumer.PROFILE, envelope, id);
        TestSupport.resend(connector, em, TrustSafetyEventConsumer.PROFILE, envelope, id);
        assertEquals(1, TestSupport.count(em,
                "select count(*) from trust_safety.moderation_case where subject_id = ?1", ORG));
        vettingCase = TestSupport.caseOf(em, "VETTING", ORG);
        assertEquals(1, TestSupport.outboxCount(em, "platform.trust-safety.case-opened.v1", vettingCase));
    }

    @Test
    @Order(2)
    @TestSecurity(user = "cf-member", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void theQueueIsForModerators() {
        given().when().get("/api/v1/cases").then().statusCode(403);
        given().when().get("/api/v1/cases/" + vettingCase).then().statusCode(403);
    }

    @Test
    @Order(3)
    @TestSecurity(user = "cf-moderator", roles = "moderator", augmentors = PlatformIdentityAugmentor.class)
    void moderatorsWorkTheQueue() {
        given().when().get("/api/v1/cases?kind=VETTING&unassigned=true&limit=100").then().statusCode(200)
                .body("items.findAll { it.id == '%s' }".formatted(vettingCase), hasSize(1));
        given().when().get("/api/v1/cases/" + vettingCase).then().statusCode(200).header("ETag", "\"0\"")
                .body("status", is("OPEN")).body("details.name", is("Acme Labs"));
        given().contentType(ContentType.JSON).body(Map.of()).when().post("/api/v1/cases/" + vettingCase + "/assign")
                .then().statusCode(428);
        given().contentType(ContentType.JSON).header("If-Match", "\"0\"").body(Map.of())
                .when().post("/api/v1/cases/" + vettingCase + "/assign").then().statusCode(200)
                .header("ETag", "\"1\"").body("status", is("IN_REVIEW"))
                .body("assigneeId", is(MODERATOR.personId().toString()));
        given().contentType(ContentType.JSON).body(Map.of("text", "Company register entry found"))
                .when().post("/api/v1/cases/" + vettingCase + "/notes").then().statusCode(201)
                .body("authorId", is(MODERATOR.personId().toString()));
        given().when().get("/api/v1/cases?status=IN_REVIEW&assigneeId=" + MODERATOR.personId()).then()
                .statusCode(200).body("items.id", org.hamcrest.Matchers.hasItem(vettingCase.toString()));
        given().when().get("/api/v1/cases/" + vettingCase).then().body("notes", hasSize(1));
    }

    @Test
    @Order(4)
    @TestSecurity(user = "cf-moderator", roles = "moderator", augmentors = PlatformIdentityAugmentor.class)
    void resolvingNeedsStepUp() {
        given().contentType(ContentType.JSON).header("If-Match", "\"1\"")
                .body(Map.of("outcome", "VETTED", "reason", "Checked")).when()
                .post("/api/v1/cases/" + vettingCase + "/resolve").then().statusCode(401)
                .body("code", is("STEP_UP_REQUIRED"));
    }

    @Test
    @Order(5)
    @TestSecurity(user = "cf-moderator", roles = "moderator", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void vettingPublishesOrganisationVetted() {
        given().contentType(ContentType.JSON).header("If-Match", "\"1\"")
                .body(Map.of("outcome", "UPHELD", "reason", "Wrong outcome")).when()
                .post("/api/v1/cases/" + vettingCase + "/resolve").then().statusCode(422)
                .body("code", is("INVALID_CASE_OUTCOME"));
        given().contentType(ContentType.JSON).header("If-Match", "\"1\"")
                .body(Map.of("outcome", "VETTED", "reason", "Company register entry found")).when()
                .post("/api/v1/cases/" + vettingCase + "/resolve").then().statusCode(200)
                .body("status", is("RESOLVED")).body("outcome", is("VETTED"));
        assertEquals(1, TestSupport.outboxCount(em, "platform.trust-safety.organisation-vetted.v1", ORG));
        assertTrue(TestSupport.lastEvent(em, "platform.trust-safety.organisation-vetted.v1", ORG)
                .contains("\"decision\":\"VETTED\""));
        assertEquals(1, TestSupport.outboxCount(em, "platform.trust-safety.case-resolved.v1", vettingCase));
        given().contentType(ContentType.JSON).header("If-Match", "\"2\"")
                .body(Map.of("outcome", "REJECTED", "reason", "Again")).when()
                .post("/api/v1/cases/" + vettingCase + "/resolve").then().statusCode(409)
                .body("code", is("INVALID_CASE_STATE"));
        given().when().get("/api/v1/cases?kind=VETTING&limit=100").then()
                .body("items.findAll { it.id == '%s' }".formatted(vettingCase), hasSize(0));
    }

    @Test
    @Order(6)
    @TestSecurity(user = "cf-moderator", roles = "moderator", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void disputeResolvedNamesTheDispute() {
        send(TrustSafetyEventConsumer.CONTRIBUTION, "contribution-service", "platform.contribution.disputed.v1", """
                {"contributionId":"%s","contributorId":"%s","projectId":"%s","disputeId":"%s","raisedBy":"%s"}
                """.formatted(CONTRIBUTION, UUID.randomUUID(), UUID.randomUUID(), DISPUTE, UUID.randomUUID()));
        UUID c = TestSupport.caseOf(em, "DISPUTE", CONTRIBUTION);
        given().contentType(ContentType.JSON).header("If-Match", "\"0\"")
                .body(Map.of("outcome", "UPHELD", "reason", "The work was not done")).when()
                .post("/api/v1/cases/" + c + "/resolve").then().statusCode(200);
        String event = TestSupport.lastEvent(em, "platform.trust-safety.dispute-resolved.v1", CONTRIBUTION);
        assertTrue(event.contains(DISPUTE.toString()) && event.contains("\"outcome\":\"UPHELD\"")
                && event.contains(MODERATOR.personId().toString()), event);
    }

    @Test
    @Order(7)
    @TestSecurity(user = "cf-moderator", roles = "moderator", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void rewardProblemsAndIntegrityFlagsJoinTheQueue() {
        send(TrustSafetyEventConsumer.REWARD, "reward-service", "platform.reward.problem-reported.v1", """
                {"rewardId":"%s","contributorId":"%s","funderOrganisationId":"%s","reason":"NOT_WORKING"}
                """.formatted(REWARD, UUID.randomUUID(), UUID.randomUUID()));
        UUID flagged = UUID.randomUUID();
        send(TrustSafetyEventConsumer.CONTRIBUTION, "contribution-service",
                "platform.contribution.integrity-flag-raised.v1", """
                {"flagId":"%s","contributionId":"%s","contributorId":"%s","kind":"RECIPROCITY"}
                """.formatted(UUID.randomUUID(), flagged, UUID.randomUUID()));
        UUID problem = TestSupport.caseOf(em, "REWARD_PROBLEM", REWARD);
        UUID integrity = TestSupport.caseOf(em, "INTEGRITY", flagged);
        given().when().get("/api/v1/cases/" + problem).then().statusCode(200).body("subjectType", is("REWARD"))
                .body("details.reason", is("NOT_WORKING"));
        given().when().get("/api/v1/cases/" + integrity).then().statusCode(200)
                .body("details.flagKind", is("RECIPROCITY"));
        given().contentType(ContentType.JSON).header("If-Match", "\"0\"")
                .body(Map.of("outcome", "REPLACE_CODE", "reason", "The code was already used")).when()
                .post("/api/v1/cases/" + problem + "/resolve").then().statusCode(200);
        String event = TestSupport.lastEvent(em, "platform.trust-safety.case-resolved.v1", problem);
        assertTrue(event.contains("\"kind\":\"REWARD_PROBLEM\"") && event.contains("\"subjectType\":\"REWARD\"")
                && event.contains("\"outcome\":\"REPLACE_CODE\""), event);
        given().when().get("/api/v1/cases/" + UUID.randomUUID()).then().statusCode(404)
                .body("code", is("CASE_NOT_FOUND"));
        given().when().get("/api/v1/cases?kind=REWARD_PROBLEM&limit=100").then()
                .body("items.id", org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem(problem.toString())));
        given().when().get("/api/v1/cases?status=RESOLVED&kind=REWARD_PROBLEM&limit=100").then()
                .body("items.id", org.hamcrest.Matchers.hasItem(problem.toString()));
        assertTrue(TestSupport.lastEvent(em, "platform.trust-safety.case-opened.v1", integrity)
                .contains("\"kind\":\"INTEGRITY\""));
    }
}
