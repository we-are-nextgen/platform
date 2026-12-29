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
import org.ngplatform.reward.application.RewardLifecycle;
import org.ngplatform.reward.infrastructure.messaging.RewardEventConsumer;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.ngplatform.reward.api.TestSupport.codes;
import static org.ngplatform.reward.api.TestSupport.inDays;

/**
 * Replay tests of every consumed event, with the contributor's endpoints in between (LLD 23.6, startup flow 3;
 * decisions on #45). Each event is handled once: a repeated envelope changes nothing.
 */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class RewardFlowReplayTest {

    static final UUID PROJECT = UUID.randomUUID();
    static final UUID ORG = UUID.randomUUID();
    static final UUID FUNDER = UUID.randomUUID();
    static final UUID MILESTONE = UUID.randomUUID();
    static final UUID OFFER_MILESTONE = UUID.randomUUID();
    static final UUID OFFER_PROJECT = UUID.randomUUID();
    static final UUID OFFER_DELIVERS = UUID.randomUUID();
    static final UUID OFFER_MORE = UUID.randomUUID();
    static final UUID C = TestPersonContexts.put(TestPeople.person().build("rf-contrib")).personId();
    static final UUID C2 = TestPersonContexts.put(TestPeople.person().build("rf-contrib2")).personId();
    static final UUID K0 = UUID.randomUUID();
    static final UUID K1 = UUID.randomUUID();
    static final UUID K2 = UUID.randomUUID();
    static final UUID K3 = UUID.randomUUID();
    static final UUID K4 = UUID.randomUUID();
    static final UUID K5 = UUID.randomUUID();
    static final UUID K6 = UUID.randomUUID();
    static final UUID K7 = UUID.randomUUID();

    static {
        TestPersonContexts.put(TestPeople.person().inOrganisation(FUNDER, "OWNER").build("rf-funder"));
        TestPersonContexts.put(TestPeople.person().inOrganisation(FUNDER, "MEMBER").build("rf-member"));
    }

    static final Map<UUID, String> COMMITMENTS = new java.util.HashMap<>();
    static String projectPool;

    @Inject
    @Any
    InMemoryConnector connector;
    @Inject
    @PersistenceUnit("reward")
    EntityManager em;
    @Inject
    RewardLifecycle lifecycle;

    String send(String channel, String service, String type, String data) {
        return TestSupport.send(connector, em, channel, service, type, data);
    }

    String attest(UUID contribution, UUID contributor, UUID milestone, int level) {
        String ms = milestone == null ? "" : "\"milestoneId\":\"%s\",".formatted(milestone);
        return send(RewardEventConsumer.CONTRIBUTION, "contribution-service", "platform.contribution.attested.v1", """
                {"contributionId":"%s","contributorId":"%s","projectId":"%s",%s"verifierId":"%s","type":"CODE",
                 "level":%d,"confirmedSkillIds":[],"hasOutcome":false,"countsForSkills":true,"attestedAt":"%s"}"""
                .formatted(contribution, contributor, PROJECT, ms, UUID.randomUUID(), level, OffsetDateTime.now()));
    }

    String contribution(String event, UUID contribution, UUID contributor, String extra) {
        return send(RewardEventConsumer.CONTRIBUTION, "contribution-service", "platform.contribution." + event + ".v1",
                "{\"contributionId\":\"%s\",\"contributorId\":\"%s\",\"projectId\":\"%s\"%s}"
                        .formatted(contribution, contributor, PROJECT, extra));
    }

    void identityPassed(UUID person) {
        send(RewardEventConsumer.TRUST_SAFETY, "trust-safety-service",
                "platform.trust-safety.identity-check-passed.v1",
                "{\"personId\":\"%s\",\"provider\":\"GITHUB\",\"checkedAt\":\"%s\"}"
                        .formatted(person, OffsetDateTime.now()));
    }

    UUID rewardOf(UUID contribution) {
        return (UUID) TestSupport.value(em, "select id from reward.reward where contribution_id = ?1", contribution);
    }

    String state(UUID contribution) {
        return (String) TestSupport.value(em, "select state from reward.reward where contribution_id = ?1",
                contribution);
    }

    UUID commitmentOf(UUID contribution) {
        return (UUID) TestSupport.value(em, "select commitment_id from reward.reward where contribution_id = ?1",
                contribution);
    }

    long events(String name, Object subject) {
        return TestSupport.outboxCount(em, "platform.reward." + name + ".v1", subject);
    }

    static String offer(UUID id, UUID milestone, int quantity) {
        String ms = milestone == null ? "" : ",\"milestoneId\":\"%s\"".formatted(milestone);
        return """
                {"offerId":"%s","projectId":"%s","organisationId":"%s","type":"VOUCHER",
                 "funderOrganisationId":"%s","quantity":%d%s}""".formatted(id, PROJECT, ORG, FUNDER, quantity, ms);
    }

    @Test
    @Order(1)
    void offersArriveFromProjectService() {
        for (var o : Map.of(OFFER_MILESTONE, 1, OFFER_PROJECT, 2, OFFER_DELIVERS, 1, OFFER_MORE, 1).entrySet()) {
            send(RewardEventConsumer.PROJECT, "project-service", "platform.project.reward-offer-added.v1",
                    offer(o.getKey(), o.getKey() == OFFER_MILESTONE ? MILESTONE : null, o.getValue()));
        }
    }

    @Test
    @Order(2)
    @TestSecurity(user = "rf-funder", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void funderCommitsEveryOffer() {
        String base = "/api/v1/projects/" + PROJECT + "/funding-commitments";
        for (UUID offer : new UUID[]{OFFER_MILESTONE, OFFER_PROJECT, OFFER_DELIVERS, OFFER_MORE}) {
            boolean pool = offer == OFFER_MILESTONE || offer == OFFER_PROJECT;
            var created = given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                    .body(Map.of("rewardOfferId", offer.toString(), "funderOrganisationId", FUNDER.toString(),
                            "method", pool ? "CODE_POOL" : "FUNDER_DELIVERS",
                            "quantity", offer == OFFER_PROJECT ? 2 : 1))
                    .when().post(base).then().statusCode(201).extract();
            COMMITMENTS.put(offer, created.path("id"));
            if (pool) {
                String poolId = created.path("poolId");
                String body = offer == OFFER_MILESTONE ? codes("MS-CODE-1", inDays(90))
                        : codes("ALL-CODE-1", inDays(90), "ALL-CODE-2", inDays(120));
                given().contentType(ContentType.JSON).body(body).when().post("/api/v1/code-pools/" + poolId + "/codes")
                        .then().statusCode(200);
                if (offer == OFFER_PROJECT) {
                    projectPool = poolId;
                }
            } else {
                given().when().post("/api/v1/funding-commitments/" + created.path("id") + "/accept-obligation")
                        .then().statusCode(200);
            }
        }
        assertEquals(4, TestSupport.count(em,
                "select count(*) from reward.funding_commitment where project_id = ?1 and status = 'COMMITTED'",
                PROJECT));
    }

    @Test
    @Order(3)
    void levelOneEarnsNothing() {
        attest(K0, C, MILESTONE, 1);
        assertNull(rewardOf(K0));
    }

    @Test
    @Order(4)
    void attestedContributionIsEarnedAndHeldUntilTheIdentityCheckOnce() {
        String id = UUID.randomUUID().toString();
        String envelope = TestSupport.event(id, "contribution-service", "platform.contribution.attested.v1", """
                {"contributionId":"%s","contributorId":"%s","projectId":"%s","milestoneId":"%s","verifierId":"%s",
                 "type":"CODE","level":2,"confirmedSkillIds":[],"hasOutcome":false,"countsForSkills":true,
                 "attestedAt":"%s"}""".formatted(K1, C, PROJECT, MILESTONE, UUID.randomUUID(), OffsetDateTime.now()));
        TestSupport.resend(connector, em, RewardEventConsumer.CONTRIBUTION, envelope, id);
        connector.source(RewardEventConsumer.CONTRIBUTION).send(envelope);
        contribution("rejected", UUID.randomUUID(), C, ""); // handled after the replay on the same queue
        assertEquals("HELD", state(K1));
        assertEquals(1, TestSupport.count(em, "select count(*) from reward.reward where contribution_id = ?1", K1));
        UUID reward = rewardOf(K1);
        assertEquals(1, events("earned", reward));
        assertEquals(1, events("held", reward));
        assertTrue(TestSupport.lastEvent(em, "platform.reward.held.v1", reward).contains("\"IDENTITY\""));
        assertEquals(UUID.fromString(COMMITMENTS.get(OFFER_MILESTONE)), commitmentOf(K1));
    }

    @Test
    @Order(5)
    @TestSecurity(user = "rf-contrib", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void heldRewardIsListedButCannotBeClaimed() {
        given().when().get("/api/v1/me/rewards").then().statusCode(200).body("items", hasSize(1))
                .body("items[0].state", is("HELD")).body("items[0].holdReasons", contains("IDENTITY"));
        given().when().post("/api/v1/rewards/" + rewardOf(K1) + "/claim").then().statusCode(409)
                .body("code", is("REWARD_HELD"));
    }

    @Test
    @Order(6)
    void passedIdentityCheckReleasesAndDeliversACode() {
        identityPassed(C);
        assertEquals("DELIVERED", state(K1));
        assertEquals(1, events("released", rewardOf(K1)));
        assertEquals(1, events("delivered", rewardOf(K1)));
    }

    @Test
    @Order(7)
    @TestSecurity(user = "rf-contrib", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void claimNeedsStepUp() {
        given().when().post("/api/v1/rewards/" + rewardOf(K1) + "/claim").then().statusCode(401)
                .body("code", is("STEP_UP_REQUIRED"));
        given().when().get("/api/v1/rewards/" + rewardOf(K1)).then().statusCode(200).body("state", is("DELIVERED"));
    }

    @Test
    @Order(8)
    @TestSecurity(user = "rf-contrib", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void contributorSeesTheCodeAndConfirms() {
        given().when().post("/api/v1/rewards/" + rewardOf(K1) + "/claim").then().statusCode(200)
                .header("Cache-Control", "no-store").body("code", is("MS-CODE-1"));
        assertNotNull(TestSupport.value(em, "select revealed_at from reward.reward where id = ?1", rewardOf(K1)));
        given().when().post("/api/v1/rewards/" + rewardOf(K1) + "/confirm").then().statusCode(200)
                .body("state", is("FULFILLED"));
        assertTrue(TestSupport.lastEvent(em, "platform.reward.fulfilled.v1", rewardOf(K1))
                .contains("\"confirmed\":true"));
        given().when().post("/api/v1/rewards/" + rewardOf(K1) + "/confirm").then().statusCode(409)
                .body("code", is("INVALID_REWARD_STATE"));
    }

    @Test
    @Order(9)
    @TestSecurity(user = "rf-contrib2", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void othersCannotSeeOrClaimTheReward() {
        given().when().post("/api/v1/rewards/" + rewardOf(K1) + "/claim").then().statusCode(404)
                .body("code", is("REWARD_NOT_FOUND"));
        given().when().get("/api/v1/rewards/" + rewardOf(K1)).then().statusCode(404);
    }

    @Test
    @Order(10)
    void fullMilestoneOfferFallsBackToTheProjectOffer() {
        attest(K2, C, MILESTONE, 3);
        assertEquals("DELIVERED", state(K2));
        assertEquals(UUID.fromString(COMMITMENTS.get(OFFER_PROJECT)), commitmentOf(K2));
    }

    @Test
    @Order(11)
    @TestSecurity(user = "rf-contrib", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void contributorReportsAProblem() {
        given().contentType(ContentType.JSON).body(Map.of("reason", "NOT_WORKING", "detail", "Rejected at checkout"))
                .when().post("/api/v1/rewards/" + rewardOf(K2) + "/problems").then().statusCode(200)
                .body("state", is("PROBLEM"));
        assertTrue(TestSupport.lastEvent(em, "platform.reward.problem-reported.v1", rewardOf(K2))
                .contains(FUNDER.toString()));
    }

    @Test
    @Order(12)
    void resolvedProblemCaseGetsAReplacementCode() {
        UUID old = (UUID) TestSupport.value(em,
                "select id from reward.reward_code where assigned_reward_id = ?1 and state = 'ASSIGNED'", rewardOf(K2));
        UUID caseId = UUID.randomUUID();
        send(RewardEventConsumer.TRUST_SAFETY, "trust-safety-service", "platform.trust-safety.case-resolved.v1", """
                {"caseId":"%s","kind":"REWARD_PROBLEM","subjectType":"REWARD","subjectId":"%s","outcome":"UPHELD"}"""
                .formatted(caseId, rewardOf(K2)));
        assertEquals("DELIVERED", state(K2));
        assertEquals(caseId, TestSupport.value(em, "select problem_case_id from reward.reward where id = ?1",
                rewardOf(K2)));
        assertEquals("REVOKED", TestSupport.value(em, "select state from reward.reward_code where id = ?1", old));
    }

    @Test
    @Order(13)
    @TestSecurity(user = "rf-contrib", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void replacementCodeIsTheNextToExpire() {
        given().when().post("/api/v1/rewards/" + rewardOf(K2) + "/claim").then().statusCode(200)
                .body("code", is("ALL-CODE-2"));
    }

    @Test
    @Order(14)
    void emptyPoolLeavesTheRewardEarnedAndTellsTheFunderOnce() {
        attest(K3, C, null, 2);
        assertEquals("EARNED", state(K3));
        assertEquals(1, events("code-pool-low", projectPool));
    }

    @Test
    @Order(15)
    @TestSecurity(user = "rf-contrib", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void claimOnAnEmptyPoolIsExhausted() {
        given().when().post("/api/v1/rewards/" + rewardOf(K3) + "/claim").then().statusCode(409)
                .body("code", is("POOL_EXHAUSTED"));
        assertEquals(1, events("code-pool-low", projectPool));
    }

    @Test
    @Order(16)
    @TestSecurity(user = "rf-funder", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void toppingUpDeliversWaitingRewards() {
        given().contentType(ContentType.JSON).body(codes("ALL-CODE-3", inDays(60)))
                .when().post("/api/v1/code-pools/" + projectPool + "/codes").then().statusCode(200);
        assertEquals("DELIVERED", state(K3));
        assertNull(TestSupport.value(em, "select low_since from reward.code_pool where id = ?1",
                UUID.fromString(projectPool)));
    }

    @Test
    @Order(17)
    void disputeKeepsTheRewardHeldUntilItCloses() {
        attest(K4, C2, null, 2);
        assertEquals(UUID.fromString(COMMITMENTS.get(OFFER_DELIVERS)), commitmentOf(K4));
        assertEquals("HELD", state(K4));
        contribution("disputed", K4, C2, ",\"disputeId\":\"%s\",\"raisedBy\":\"%s\"".formatted(UUID.randomUUID(),
                UUID.randomUUID()));
        identityPassed(C2);
        assertEquals("HELD", state(K4));
        assertEquals("DISPUTE", TestSupport.value(em,
                "select array_to_string(hold_reasons, ',') from reward.reward where contribution_id = ?1", K4));
        contribution("dispute-resolved", K4, C2, ",\"disputeId\":\"%s\",\"outcome\":\"DISMISSED\",\"status\":\"VERIFIED\""
                .formatted(UUID.randomUUID()));
        assertEquals("EARNED", state(K4));
        assertEquals(1, events("released", rewardOf(K4)));
    }

    @Test
    @Order(18)
    @TestSecurity(user = "rf-member", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void funderMemberReportsDelivery() {
        given().contentType(ContentType.JSON).body(Map.of("deliveredAt", OffsetDateTime.now().minusDays(20).toString()))
                .when().post("/api/v1/rewards/" + rewardOf(K4) + "/delivered").then().statusCode(200)
                .body("state", is("DELIVERED"));
        given().contentType(ContentType.JSON).body(Map.of())
                .when().post("/api/v1/rewards/" + rewardOf(K3) + "/delivered").then().statusCode(409)
                .body("code", is("INVALID_REWARD_STATE"));
    }

    @Test
    @Order(19)
    @TestSecurity(user = "rf-contrib2", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void funderDeliveredRewardHasNoCodeToShow() {
        given().when().post("/api/v1/rewards/" + rewardOf(K4) + "/claim").then().statusCode(409)
                .body("code", is("INVALID_REWARD_STATE"));
        given().contentType(ContentType.JSON).body(Map.of()).when().post("/api/v1/rewards/" + rewardOf(K4)
                + "/delivered").then().statusCode(403);
    }

    @Test
    @Order(20)
    void withdrawnRewardsFreeTheirPlace() {
        attest(K5, C, null, 2);
        assertEquals(UUID.fromString(COMMITMENTS.get(OFFER_MORE)), commitmentOf(K5));
        assertEquals("EARNED", state(K5));
        contribution("rejected", K5, C, "");
        assertEquals("WITHDRAWN", state(K5));
        assertTrue(TestSupport.lastEvent(em, "platform.reward.withdrawn.v1", rewardOf(K5))
                .contains("CONTRIBUTION_REJECTED"));
        attest(K6, C, null, 2);
        assertEquals(UUID.fromString(COMMITMENTS.get(OFFER_MORE)), commitmentOf(K6));
        attest(K7, C, null, 2);
        assertNull(rewardOf(K7));
    }

    @Test
    @Order(21)
    void upheldDisputeWithdrawsTheReward() {
        contribution("disputed", K6, C, ",\"disputeId\":\"%s\",\"raisedBy\":\"%s\"".formatted(UUID.randomUUID(),
                UUID.randomUUID()));
        assertEquals("HELD", state(K6));
        contribution("dispute-resolved", K6, C, ",\"disputeId\":\"%s\",\"outcome\":\"UPHELD\",\"status\":\"REJECTED\""
                .formatted(UUID.randomUUID()));
        assertEquals("WITHDRAWN", state(K6));
        assertTrue(TestSupport.lastEvent(em, "platform.reward.withdrawn.v1", rewardOf(K6))
                .contains("DISPUTE_UPHELD"));
    }

    @Test
    @Order(22)
    void jobsFulfilAfterThePeriodAndExpireUnclaimedCodes() {
        lifecycle.fulfilDue();
        assertEquals("FULFILLED", state(K4));
        assertTrue(TestSupport.lastEvent(em, "platform.reward.fulfilled.v1", rewardOf(K4))
                .contains("\"confirmed\":false"));
        assertEquals("DELIVERED", state(K3));
        TestSupport.execute(em, "update reward.reward_code set expires_at = ?1 where assigned_reward_id = ?2",
                OffsetDateTime.now().minusDays(40), rewardOf(K3));
        lifecycle.expireUnclaimed();
        assertEquals("EXPIRED", state(K3));
        assertEquals("DELIVERED", state(K2));
    }

    @Test
    @Order(23)
    void erasureKeepsRewardsUnderAPseudonym() {
        UUID reward = rewardOf(K4);
        send(RewardEventConsumer.PROFILE, "profile-service", "platform.profile.person-erased.v1",
                "{\"personId\":\"%s\",\"erasedAt\":\"%s\"}".formatted(C2, OffsetDateTime.now()));
        UUID now = (UUID) TestSupport.value(em, "select contributor_id from reward.reward where id = ?1", reward);
        assertNotEquals(C2, now);
        assertEquals(0, TestSupport.count(em, "select count(*) from reward.identity_status where person_id = ?1", C2));
        assertEquals(0, TestSupport.count(em, "select count(*) from reward.reward_event where actor_id = ?1", C2));
    }

    @Test
    @Order(24)
    @TestSecurity(user = "rf-contrib2", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void erasedPersonHasNoRewardsLeft() {
        given().when().get("/api/v1/me/rewards").then().statusCode(200).body("items", hasSize(0));
    }

    @Test
    @Order(25)
    @TestSecurity(user = "rf-contrib", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void rewardsArePagedAndFilteredByState() {
        given().queryParam("limit", 2).when().get("/api/v1/me/rewards").then().statusCode(200)
                .body("items", hasSize(2)).body("nextCursor", org.hamcrest.Matchers.notNullValue());
        given().queryParam("state", "WITHDRAWN").when().get("/api/v1/me/rewards").then().statusCode(200)
                .body("items", hasSize(2));
    }
}
