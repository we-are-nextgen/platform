package org.ngplatform.contribution.api;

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
import org.ngplatform.contribution.infrastructure.messaging.ContributionEventConsumer;
import org.ngplatform.platform.security.PersonContext;
import org.ngplatform.platform.security.PlatformIdentityAugmentor;
import org.ngplatform.platform.test.TestPeople;
import org.ngplatform.platform.test.TestPersonContexts;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Step 3d: the internal contribution summary, served from contribution.person-summary and cleared when the
 * person's verified records change; and paging through the attestation queue.
 */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SummaryApiTest {

    static final UUID ORG = UUID.randomUUID();
    static final UUID PROJECT = UUID.randomUUID();
    static final PersonContext OWNER = TestPersonContexts.put(TestPeople.person().build("s-owner"));
    static final PersonContext DEV = TestPersonContexts.put(TestPeople.person().build("s-dev"));
    static final List<String> submitted = new ArrayList<>();

    @PersistenceUnit("contribution")
    EntityManager em;

    @Inject
    @Any
    InMemoryConnector connector;

    static String summary() {
        return "/internal/v1/people/" + DEV.personId() + "/contribution-summary";
    }

    @Test
    @Order(1)
    void aVettedProject() {
        connector.source(ContributionEventConsumer.PROFILE).send(TestSupport.profileEvent("organisation-changed", """
                {"organisationId":"%s","name":"Org","type":"STARTUP","status":"VETTED"}""".formatted(ORG)));
        connector.source(ContributionEventConsumer.PROJECT).send(
                TestSupport.memberAdded(UUID.randomUUID().toString(), PROJECT, ORG, OWNER.personId(), "OWNER"));
        connector.source(ContributionEventConsumer.PROJECT).send(
                TestSupport.memberAdded(UUID.randomUUID().toString(), PROJECT, ORG, DEV.personId(), "MEMBER"));
        connector.source(ContributionEventConsumer.PROJECT)
                .send(TestSupport.stateChanged(PROJECT, ORG, "OPEN", "IN_PROGRESS"));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(1L,
                io.quarkus.narayana.jta.QuarkusTransaction.requiringNew().call(() -> ((Number) em.createNativeQuery(
                        "select count(*) from contribution.project_ref where project_id = ?1 and organisation_id = ?2")
                        .setParameter(1, PROJECT).setParameter(2, ORG).getSingleResult()).longValue())));
    }

    @Test
    @Order(2)
    @TestSecurity(user = "s-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void theDeveloperSubmitsThree() {
        for (int i = 1; i <= 3; i++) {
            var body = new java.util.HashMap<>(TestSupport.newContribution(PROJECT, "Summary " + i));
            body.put("evidence", List.of(Map.of("kind", "LINK", "url", "https://example.org/" + i)));
            submitted.add(given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID().toString())
                    .body(body).when().post("/api/v1/contributions").then().statusCode(201).extract().path("id"));
        }
    }

    @Test
    @Order(3)
    @TestSecurity(user = "s-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void theSummaryIsForServicesOnly() {
        given().when().get(summary()).then().statusCode(403);
    }

    @Test
    @Order(4)
    @TestSecurity(user = "nextgen-service", roles = "service")
    void nothingVerifiedYet() {
        given().when().get(summary()).then().statusCode(200).body("personId", is(DEV.personId().toString()))
                .body("verifiedCount", is(0)).body("projectCount", is(0)).body("lastVerifiedAt", nullValue());
    }

    @Test
    @Order(5)
    @TestSecurity(user = "s-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void theQueuePagesThroughTheRecords() {
        String cursor = given().when().get("/api/v1/me/attestation-queue?limit=2").then().statusCode(200)
                .body("items", hasSize(2)).body("nextCursor", notNullValue()).extract().path("nextCursor");
        given().when().get("/api/v1/me/attestation-queue?limit=2&cursor=" + cursor).then().statusCode(200)
                .body("items", hasSize(1)).body("items[0].contributionId", is(submitted.get(2)))
                .body("nextCursor", nullValue());
    }

    @Test
    @Order(6)
    @TestSecurity(user = "s-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void theOwnerAttestsTwo() {
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID().toString())
                .body(Map.of("decision", "ATTEST")).when()
                .post("/api/v1/contributions/" + submitted.get(0) + "/attestations").then().statusCode(201);
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID().toString())
                .body(Map.of("decision", "ATTEST", "level", 3)).when()
                .post("/api/v1/contributions/" + submitted.get(1) + "/attestations").then().statusCode(422);
    }

    /** The summary was cached with nothing verified; the attestation cleared it after its commit. */
    @Test
    @Order(7)
    @TestSecurity(user = "nextgen-service", roles = "service")
    void theCachedSummaryWasCleared() {
        given().when().get(summary()).then().statusCode(200).body("verifiedCount", is(1))
                .body("level2Count", is(1)).body("level3Count", is(0)).body("projectCount", is(1))
                .body("lastVerifiedAt", notNullValue());
    }

    @Test
    @Order(8)
    @TestSecurity(user = "s-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void withdrawingClearsItToo() {
        given().when().post("/api/v1/contributions/" + submitted.get(0) + "/withdraw").then().statusCode(200);
    }

    @Test
    @Order(9)
    @TestSecurity(user = "nextgen-service", roles = "service")
    void theWithdrawnRecordNoLongerCounts() {
        given().when().get(summary()).then().statusCode(200).body("verifiedCount", is(0));
    }
}
