package org.ngplatform.reward.api;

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
import org.ngplatform.platform.security.PlatformIdentityAugmentor;
import org.ngplatform.platform.test.TestPeople;
import org.ngplatform.platform.test.TestPersonContexts;
import org.ngplatform.reward.infrastructure.messaging.RewardEventConsumer;

import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.ngplatform.reward.api.TestSupport.codes;
import static org.ngplatform.reward.api.TestSupport.inDays;

/** Contract tests of the funder endpoints (LLD 23.6; decisions on #45). */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FundingApiTest {

    static final UUID PROJECT = UUID.randomUUID();
    static final UUID ORG = UUID.randomUUID();
    static final UUID FUNDER = UUID.randomUUID();
    static final UUID UNVETTED = UUID.randomUUID();
    static final UUID OFFER_POOL = UUID.randomUUID();
    static final UUID OFFER_DELIVERS = UUID.randomUUID();
    static final UUID OFFER_UNVETTED = UUID.randomUUID();
    static final UUID OFFER_DROPPED = UUID.randomUUID();
    static final UUID KEY = UUID.randomUUID();
    static final UUID PROJECT_OWNER = TestPersonContexts.put(TestPeople.person().build("fa-project-owner"))
            .personId();

    static {
        TestPersonContexts.put(TestPeople.person().inOrganisation(FUNDER, "OWNER").build("fa-funder"));
        TestPersonContexts.put(TestPeople.person().inOrganisation(FUNDER, "MEMBER").build("fa-member"));
        TestPersonContexts.put(TestPeople.person().inOrganisation(UNVETTED, "OWNER", false).build("fa-unvetted"));
        TestPersonContexts.put(TestPeople.person().inOrganisation(UUID.randomUUID(), "OWNER").build("fa-stranger"));
    }

    static String commitmentId;
    static String poolId;
    static String deliversId;
    static String droppedId;

    @Inject
    @Any
    InMemoryConnector connector;
    @Inject
    @PersistenceUnit("reward")
    EntityManager em;

    String project(String type, String data) {
        return TestSupport.send(connector, em, RewardEventConsumer.PROJECT, "project-service", type, data);
    }

    static String offer(UUID id, UUID funder, int quantity) {
        return """
                {"offerId":"%s","projectId":"%s","organisationId":"%s","type":"VOUCHER",
                 "funderOrganisationId":"%s","quantity":%d}""".formatted(id, PROJECT, ORG, funder, quantity);
    }

    static Map<String, Object> commit(UUID offer, UUID funder, String method, int quantity) {
        return Map.of("rewardOfferId", offer.toString(), "funderOrganisationId", funder.toString(), "method", method,
                "quantity", quantity);
    }

    static String base() {
        return "/api/v1/projects/" + PROJECT + "/funding-commitments";
    }

    @Test
    @Order(1)
    void projectEventsFillTheReadModels() {
        project("platform.project.member-added.v1", """
                {"projectId":"%s","organisationId":"%s","personId":"%s","role":"OWNER"}"""
                .formatted(PROJECT, ORG, PROJECT_OWNER));
        project("platform.project.reward-offer-added.v1", offer(OFFER_POOL, FUNDER, 2));
        project("platform.project.reward-offer-added.v1", offer(OFFER_DELIVERS, FUNDER, 1));
        project("platform.project.reward-offer-added.v1", offer(OFFER_UNVETTED, UNVETTED, 1));
        project("platform.project.reward-offer-added.v1", offer(OFFER_DROPPED, FUNDER, 1));
        assertEquals(4, TestSupport.count(em, "select count(*) from reward.reward_offer where project_id = ?1",
                PROJECT));
    }

    @Test
    @Order(2)
    @TestSecurity(user = "fa-funder", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void commitmentsMatchTheirOffer() {
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(commit(OFFER_POOL, FUNDER, "CODE_POOL", 3)).when().post(base()).then().statusCode(400)
                .body("code", is("VALIDATION_FAILED")).body("errors[0].field", is("quantity"));
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(commit(UUID.randomUUID(), FUNDER, "CODE_POOL", 1)).when().post(base()).then().statusCode(400)
                .body("errors[0].code", is("UNKNOWN_OFFER"));
        given().contentType(ContentType.JSON)
                .body(commit(OFFER_POOL, FUNDER, "CODE_POOL", 2)).when().post(base()).then().statusCode(400);
    }

    @Test
    @Order(3)
    @TestSecurity(user = "fa-member", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void onlyTheFunderOwnerCommits() {
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(commit(OFFER_POOL, FUNDER, "CODE_POOL", 2)).when().post(base()).then().statusCode(403)
                .body("code", is("FORBIDDEN"));
    }

    @Test
    @Order(4)
    @TestSecurity(user = "fa-unvetted", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void unvettedFundersCannotCommit() {
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(commit(OFFER_UNVETTED, UNVETTED, "CODE_POOL", 1)).when().post(base()).then().statusCode(409)
                .body("code", is("FUNDER_NOT_VETTED"));
    }

    @Test
    @Order(5)
    @TestSecurity(user = "fa-funder", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void funderCommitsOnceWithAPool() {
        commitmentId = given().contentType(ContentType.JSON).header("Idempotency-Key", KEY)
                .body(commit(OFFER_POOL, FUNDER, "CODE_POOL", 2)).when().post(base()).then().statusCode(201)
                .body("status", is("PENDING")).body("method", is("CODE_POOL")).body("type", is("VOUCHER"))
                .body("poolId", notNullValue()).extract().path("id");
        poolId = given().contentType(ContentType.JSON).header("Idempotency-Key", KEY)
                .body(commit(OFFER_POOL, FUNDER, "CODE_POOL", 2)).when().post(base()).then().statusCode(201)
                .body("id", is(commitmentId)).extract().path("poolId");
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(commit(OFFER_POOL, FUNDER, "CODE_POOL", 2)).when().post(base()).then().statusCode(409)
                .body("code", is("COMMITMENT_LOCKED"));
        deliversId = given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(commit(OFFER_DELIVERS, FUNDER, "FUNDER_DELIVERS", 1)).when().post(base()).then()
                .statusCode(201).body("poolId", nullValue()).extract().path("id");
        droppedId = given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(commit(OFFER_DROPPED, FUNDER, "CODE_POOL", 1)).when().post(base()).then()
                .statusCode(201).extract().path("id");
    }

    @Test
    @Order(6)
    @TestSecurity(user = "fa-funder", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void uploadNeedsStepUp() {
        given().contentType(ContentType.JSON).body(codes("A-1", inDays(90)))
                .when().post("/api/v1/code-pools/" + poolId + "/codes").then().statusCode(401)
                .body("code", is("STEP_UP_REQUIRED"));
        given().when().post("/api/v1/funding-commitments/" + deliversId + "/accept-obligation").then()
                .statusCode(401).body("code", is("STEP_UP_REQUIRED"));
    }

    @Test
    @Order(7)
    @TestSecurity(user = "fa-funder", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void uploadedCodesAreCheckedAndStoredEncrypted() {
        given().contentType(ContentType.JSON).body(codes("SOON-1", inDays(10)))
                .when().post("/api/v1/code-pools/" + poolId + "/codes").then().statusCode(409)
                .body("code", is("CODE_EXPIRES_TOO_SOON"));
        given().contentType(ContentType.JSON).body(codes("GIFT-AAA-111", inDays(90), "SOON-2", inDays(29),
                        "GIFT-AAA-111", inDays(120)))
                .when().post("/api/v1/code-pools/" + poolId + "/codes").then().statusCode(200)
                .body("accepted", is(1)).body("rejected", hasSize(2))
                .body("rejected[0].index", is(1)).body("rejected[0].code", is("CODE_EXPIRES_TOO_SOON"))
                .body("rejected[1].index", is(2)).body("rejected[1].code", is("DUPLICATE"));
        assertEquals(0, TestSupport.outboxCount(em, "platform.reward.committed.v1", commitmentId));
        given().contentType("text/csv").body("value,expiresAt,valueHint\nGIFT-BBB-222," + inDays(100) + ",EUR 50\n")
                .when().post("/api/v1/code-pools/" + poolId + "/codes").then().statusCode(200)
                .body("accepted", is(1)).body("rejected", hasSize(0));
        assertEquals(1, TestSupport.outboxCount(em, "platform.reward.committed.v1", commitmentId));
        assertEquals("COMMITTED", TestSupport.value(em,
                "select status from reward.funding_commitment where id = ?1", UUID.fromString(commitmentId)));
        byte[] stored = (byte[]) TestSupport.value(em,
                "select encrypted_value from reward.reward_code where pool_id = ?1 and value_hint = 'EUR 50'",
                UUID.fromString(poolId));
        assertFalse(new String(stored, java.nio.charset.StandardCharsets.ISO_8859_1).contains("GIFT-BBB-222"));
    }

    @Test
    @Order(8)
    @TestSecurity(user = "fa-funder", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void funderAcceptsTheObligationOnce() {
        given().when().post("/api/v1/funding-commitments/" + deliversId + "/accept-obligation").then()
                .statusCode(200).body("status", is("COMMITTED")).body("acceptedBy", notNullValue());
        given().when().post("/api/v1/funding-commitments/" + deliversId + "/accept-obligation").then()
                .statusCode(409).body("code", is("COMMITMENT_LOCKED"));
        given().when().post("/api/v1/funding-commitments/" + commitmentId + "/accept-obligation").then()
                .statusCode(409).body("code", is("COMMITMENT_LOCKED"));
        assertEquals(1, TestSupport.outboxCount(em, "platform.reward.committed.v1", deliversId));
    }

    @Test
    @Order(9)
    @TestSecurity(user = "fa-member", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void membersSeeCountsNeverValues() {
        given().when().get("/api/v1/code-pools/" + poolId).then().statusCode(200)
                .body("counts.available", is(2)).body("counts.assigned", is(0)).body("counts.openDemand", is(2))
                .body("minimumUsableDays", is(30)).body(not(containsString("GIFT-")));
        given().when().get(base()).then().statusCode(200).body("items", hasSize(3));
        given().when().post("/api/v1/code-pools/" + poolId + "/codes/" + UUID.randomUUID() + "/revoke").then()
                .statusCode(403);
    }

    @Test
    @Order(10)
    @TestSecurity(user = "fa-project-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void projectOwnerListsEveryCommitment() {
        given().queryParam("limit", 2).when().get(base()).then().statusCode(200).body("items", hasSize(2))
                .body("nextCursor", notNullValue());
        given().when().get("/api/v1/code-pools/" + poolId).then().statusCode(403);
    }

    @Test
    @Order(11)
    @TestSecurity(user = "fa-stranger", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void othersCannotListCommitments() {
        given().when().get(base()).then().statusCode(403);
        given().when().get("/api/v1/code-pools/" + UUID.randomUUID()).then().statusCode(404)
                .body("code", is("COMMITMENT_NOT_FOUND"));
    }

    @Test
    @Order(12)
    @TestSecurity(user = "fa-funder", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void revokingACodeLeavesThePoolLow() {
        UUID code = (UUID) TestSupport.value(em,
                "select id from reward.reward_code where pool_id = ?1 and value_hint = 'EUR 50'",
                UUID.fromString(poolId));
        given().when().post("/api/v1/code-pools/" + poolId + "/codes/" + code + "/revoke").then().statusCode(204);
        given().when().post("/api/v1/code-pools/" + poolId + "/codes/" + code + "/revoke").then().statusCode(204);
        given().when().post("/api/v1/code-pools/" + poolId + "/codes/" + UUID.randomUUID() + "/revoke").then()
                .statusCode(404);
        given().when().get("/api/v1/code-pools/" + poolId).then().statusCode(200)
                .body("counts.available", is(1)).body("counts.revoked", is(1));
        assertEquals(1, TestSupport.outboxCount(em, "platform.reward.code-pool-low.v1", poolId));
    }

    @Test
    @Order(13)
    void removingAnOfferWithdrawsItsPendingCommitmentQuietly() {
        project("platform.project.reward-offer-removed.v1",
                "{\"offerId\":\"%s\",\"projectId\":\"%s\"}".formatted(OFFER_DROPPED, PROJECT));
        assertEquals("WITHDRAWN", TestSupport.value(em,
                "select status from reward.funding_commitment where id = ?1", UUID.fromString(droppedId)));
        assertEquals(0, TestSupport.outboxCount(em, "platform.reward.commitment-withdrawn.v1", droppedId));
    }

    @Test
    @Order(14)
    @TestSecurity(user = "fa-funder", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void funderWithdrawsBeforeTheProjectOpens() {
        given().when().post("/api/v1/funding-commitments/" + deliversId + "/withdraw").then().statusCode(200)
                .body("status", is("WITHDRAWN"));
        assertEquals(1, TestSupport.outboxCount(em, "platform.reward.commitment-withdrawn.v1", deliversId));
        project("platform.project.state-changed.v1", """
                {"projectId":"%s","organisationId":"%s","from":"IN_REVIEW","to":"OPEN"}""".formatted(PROJECT, ORG));
        given().when().post("/api/v1/funding-commitments/" + commitmentId + "/withdraw").then().statusCode(409)
                .body("code", is("COMMITMENT_LOCKED"));
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(commit(OFFER_DELIVERS, FUNDER, "FUNDER_DELIVERS", 1)).when().post(base()).then()
                .statusCode(409).body("code", is("COMMITMENT_LOCKED"));
    }

    @Test
    @Order(15)
    @TestSecurity(user = "fa-service", roles = "service")
    void servicesAllocateBootcampSeatCodesAllOrNothing() {
        UUID key = UUID.randomUUID();
        UUID person = UUID.randomUUID();
        Map<String, Object> one = Map.of("personId", person.toString(), "bootcampId", UUID.randomUUID().toString());
        String allocation = given().contentType(ContentType.JSON).header("Idempotency-Key", key).body(one)
                .when().post("/internal/v1/code-pools/" + poolId + "/allocations").then().statusCode(201)
                .body("rewardIds", hasSize(1)).body("personId", is(person.toString())).extract().path("allocationId");
        given().contentType(ContentType.JSON).header("Idempotency-Key", key).body(one)
                .when().post("/internal/v1/code-pools/" + poolId + "/allocations").then().statusCode(201)
                .body("allocationId", is(allocation)).body("rewardIds", hasSize(1));
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID()).body(one)
                .when().post("/internal/v1/code-pools/" + poolId + "/allocations").then().statusCode(409)
                .body("code", is("POOL_INSUFFICIENT"));
        assertEquals(1, TestSupport.count(em, "select count(*) from reward.reward where allocation_id = ?1",
                UUID.fromString(allocation)));
    }

    @Test
    @Order(16)
    @TestSecurity(user = "fa-funder", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void peopleCannotAllocate() {
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(Map.of("personId", UUID.randomUUID().toString(), "bootcampId", UUID.randomUUID().toString()))
                .when().post("/internal/v1/code-pools/" + poolId + "/allocations").then().statusCode(403);
    }
}
