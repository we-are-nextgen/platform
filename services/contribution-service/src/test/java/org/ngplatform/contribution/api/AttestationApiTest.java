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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Step 3c: attestations with step-up, verifier eligibility (launch exception, skill level, sponsor independence
 * per project), the quality rule and level cap, disputes and their resolution, the reciprocity flag and the
 * moderators' review, the attestation queue, and erasure of a verifier.
 */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AttestationApiTest {

    static final UUID ORG = UUID.randomUUID();
    static final UUID OTHER_ORG = UUID.randomUUID();
    static final UUID UNVETTED_ORG = UUID.randomUUID();
    static final UUID FUNDER = UUID.randomUUID();
    static final UUID PROJECT = UUID.randomUUID();
    static final UUID DEV_PROJECT = UUID.randomUUID();
    static final UUID UNVETTED_PROJECT = UUID.randomUUID();
    static final UUID SKILL = TestSupport.SKILL_3;
    static final String SCOPE = "Implemented the keyboard navigation of the checkout form, with tests";

    static final PersonContext OWNER = TestPersonContexts.put(TestPeople.person().build("a-owner"));
    static final PersonContext MAINTAINER = TestPersonContexts.put(TestPeople.person().build("a-maintainer"));
    static final PersonContext DEV = TestPersonContexts.put(TestPeople.person().build("a-dev"));
    static final PersonContext MEMBER = TestPersonContexts.put(TestPeople.person().build("a-member"));

    static final Map<String, String> ids = new HashMap<>();

    @PersistenceUnit("contribution")
    EntityManager em;

    @Inject
    @Any
    InMemoryConnector connector;

    void send(String channel, String event) {
        connector.source(channel).send(event);
    }

    long count(String sql, Object... params) {
        return io.quarkus.narayana.jta.QuarkusTransaction.requiringNew().call(() -> {
            var q = em.createNativeQuery(sql);
            for (int i = 0; i < params.length; i++) {
                q.setParameter(i + 1, params[i]);
            }
            return ((Number) q.getSingleResult()).longValue();
        });
    }

    long outbox(String type, String contribution) {
        return TestSupport.outboxCount(em, "platform.contribution." + type + ".v1", UUID.fromString(contribution));
    }

    static String submit(UUID project, String title, String outcome, boolean evidence) {
        Map<String, Object> body = new HashMap<>(Map.of("projectId", project.toString(), "type", "CODE",
                "title", title, "scope", SCOPE, "skillIds", List.of(SKILL.toString())));
        if (outcome != null) {
            body.put("outcome", outcome);
        }
        if (evidence) {
            body.put("evidence", List.of(Map.of("kind", "LINK", "url", "https://example.org/" + title.length())));
        }
        return given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID().toString())
                .body(body).when().post("/api/v1/contributions").then().statusCode(201).extract().path("id");
    }

    static io.restassured.response.ValidatableResponse decide(String contribution, Map<String, Object> body) {
        return decide(contribution, body, UUID.randomUUID().toString());
    }

    static io.restassured.response.ValidatableResponse decide(String contribution, Map<String, Object> body,
                                                              String key) {
        return given().contentType(ContentType.JSON).header("Idempotency-Key", key).body(body)
                .when().post("/api/v1/contributions/" + contribution + "/attestations").then();
    }

    static Map<String, Object> attest() {
        return Map.of("decision", "ATTEST");
    }

    static String event(String service, String type, String data) {
        return TestSupport.event(UUID.randomUUID().toString(), service, type, data);
    }

    static String skillLevel(PersonContext person, String level) {
        return event("skill-service", "platform.skill.level-changed.v1", """
                {"personId":"%s","skillId":"%s","to":"%s","dated":false,"verifiedCount":2,"distinctVerifiers":2}"""
                .formatted(person.personId(), SKILL, level));
    }

    // ---------- set-up

    @Test
    @Order(1)
    void projectsTeamsAndAVettedOrganisation() {
        for (UUID org : List.of(ORG, OTHER_ORG)) {
            send(ContributionEventConsumer.PROFILE, TestSupport.profileEvent("organisation-changed", """
                    {"organisationId":"%s","name":"Org","type":"STARTUP","status":"VETTED"}""".formatted(org)));
        }
        member(PROJECT, ORG, OWNER, "OWNER");
        member(PROJECT, ORG, MAINTAINER, "MAINTAINER");
        member(PROJECT, ORG, DEV, "MEMBER");
        member(PROJECT, ORG, MEMBER, "MEMBER");
        member(DEV_PROJECT, OTHER_ORG, DEV, "OWNER");
        member(DEV_PROJECT, OTHER_ORG, OWNER, "MEMBER");
        member(UNVETTED_PROJECT, UNVETTED_ORG, OWNER, "OWNER");
        member(UNVETTED_PROJECT, UNVETTED_ORG, DEV, "MEMBER");
        send(ContributionEventConsumer.PROJECT, TestSupport.stateChanged(PROJECT, ORG, "OPEN", "IN_PROGRESS"));
        send(ContributionEventConsumer.PROJECT, TestSupport.stateChanged(DEV_PROJECT, OTHER_ORG, "DRAFT", "OPEN"));
        send(ContributionEventConsumer.PROJECT,
                TestSupport.stateChanged(UNVETTED_PROJECT, UNVETTED_ORG, "DRAFT", "OPEN"));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertEquals(3L, count("select count(*) from contribution.project_ref where project_id in (?1, ?2, ?3)",
                    PROJECT, DEV_PROJECT, UNVETTED_PROJECT));
            assertEquals(2L, count("select count(*) from contribution.organisation_ref where organisation_id in "
                    + "(?1, ?2) and status = 'VETTED'", ORG, OTHER_ORG));
        });
    }

    void member(UUID project, UUID org, PersonContext person, String role) {
        send(ContributionEventConsumer.PROJECT,
                TestSupport.memberAdded(UUID.randomUUID().toString(), project, org, person.personId(), role));
    }

    @Test
    @Order(2)
    @TestSecurity(user = "a-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void theDeveloperSubmits() {
        ids.put("first", submit(PROJECT, "First", null, true));
        ids.put("rejected", submit(PROJECT, "Rejected one", null, true));
        ids.put("changes", submit(PROJECT, "Needs changes", null, true));
        ids.put("bare", submit(PROJECT, "No evidence", null, false));
        ids.put("outcome", submit(PROJECT, "With an outcome", "Checkout errors fell by half", true));
        ids.put("funded", submit(PROJECT, "Funded work", null, true));
        ids.put("reciprocal", submit(PROJECT, "Reciprocal", null, true));
        ids.put("capped", submit(UNVETTED_PROJECT, "Capped", null, true));
    }

    // ---------- who may decide

    @Test
    @Order(3)
    @TestSecurity(user = "a-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void attestingNeedsStepUp() {
        decide(ids.get("first"), attest()).statusCode(401).body("code", is("STEP_UP_REQUIRED"));
    }

    @Test
    @Order(4)
    @TestSecurity(user = "a-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void nobodyAttestsTheirOwnWork() {
        decide(ids.get("first"), attest()).statusCode(403).body("code", is("SELF_ATTESTATION"));
    }

    @Test
    @Order(5)
    @TestSecurity(user = "a-member", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void plainMembersDoNotDecide() {
        decide(ids.get("first"), attest()).statusCode(403).body("code", is("FORBIDDEN"));
    }

    @Test
    @Order(6)
    @TestSecurity(user = "a-maintainer", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void aMaintainerWithoutASkillLevelIsNotEligible() {
        decide(ids.get("first"), attest()).statusCode(403).body("code", is("VERIFIER_NOT_ELIGIBLE"));
    }

    @Test
    @Order(7)
    @TestSecurity(user = "a-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void theQueueHoldsTheRecordsTheCallerMayDecideOn() {
        // the owner may decide in the vetted project (launch exception), not yet in the unvetted one
        given().when().get("/api/v1/me/attestation-queue?limit=100").then().statusCode(200)
                .body("items.contributionId", hasItem(ids.get("first")))
                .body("items.contributionId", not(hasItem(ids.get("capped"))))
                .body("items.find { it.contributionId == '%s' }.title".formatted(ids.get("first")), is("First"));
    }

    @Test
    @Order(8)
    @TestSecurity(user = "a-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void aContributorHasNothingToDecide() {
        given().when().get("/api/v1/me/attestation-queue").then().statusCode(200).body("items", hasSize(0));
    }

    // ---------- decisions

    @Test
    @Order(10)
    @TestSecurity(user = "a-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void theOwnerOfAVettedProjectAttestsUnderTheLaunchException() {
        String key = UUID.randomUUID().toString();
        String first = decide(ids.get("first"), Map.of("decision", "ATTEST", "comment", "Well done"), key)
                .statusCode(201).header("Location", containsString("/attestations/"))
                .body("verifierBasis", is("VETTED_PROJECT_OWNER")).body("levelGranted", is(2))
                .body("confirmedSkillIds", hasItem(SKILL.toString())).extract().path("id");
        String again = decide(ids.get("first"), Map.of("decision", "ATTEST", "comment", "Well done"), key)
                .statusCode(201).extract().path("id");
        assertEquals(first, again, "the Idempotency-Key returns the same attestation");
        assertEquals(1, outbox("attested", ids.get("first")));

        given().when().get("/api/v1/contributions/" + ids.get("first")).then().statusCode(200)
                .body("status", is("VERIFIED")).body("level", is(2)).body("verifiedAt", notNullValue())
                .body("attestation.id", is(first)).body("openFlags", hasSize(0));
        decide(ids.get("first"), attest()).statusCode(409).body("code", is("INVALID_CONTRIBUTION_STATE"));
    }

    @Test
    @Order(11)
    @TestSecurity(user = "a-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void qualityLevelThreeAndRequestsForChanges() {
        decide(ids.get("bare"), attest()).statusCode(422).body("code", is("EVIDENCE_REQUIRED"));
        decide(ids.get("changes"), Map.of("decision", "ATTEST", "level", 3)).statusCode(422)
                .body("code", is("OUTCOME_EVIDENCE_REQUIRED"));
        decide(ids.get("outcome"), Map.of("decision", "ATTEST", "level", 3)).statusCode(201)
                .body("levelGranted", is(3));
        decide(ids.get("changes"), Map.of("decision", "REQUEST_CHANGES")).statusCode(400)
                .body("code", is("VALIDATION_FAILED"));
        decide(ids.get("changes"), Map.of("decision", "REQUEST_CHANGES", "comment", "Add the tests"))
                .statusCode(201).body("decision", is("REQUEST_CHANGES")).body("levelGranted", nullValue());
        given().when().get("/api/v1/contributions/" + ids.get("changes")).then()
                .body("status", is("CHANGES_REQUESTED")).body("attestation.comment", is("Add the tests"));
        assertEquals(1, outbox("attested", ids.get("outcome")));
        assertEquals(0, outbox("attested", ids.get("changes")));
    }

    @Test
    @Order(12)
    void theMaintainerReachesDemonstrated() {
        send(ContributionEventConsumer.SKILL, skillLevel(MAINTAINER, "DEMONSTRATED"));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(1L, count(
                "select count(*) from contribution.skill_level_ref where person_id = ?1", MAINTAINER.personId())));
    }

    @Test
    @Order(13)
    @TestSecurity(user = "a-maintainer", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void aMaintainerWithTheSkillRejects() {
        decide(ids.get("rejected"), Map.of("decision", "REJECT", "comment", "x".repeat(300))).statusCode(201)
                .body("verifierBasis", is("SKILL_LEVEL"));
        given().when().get("/api/v1/contributions/" + ids.get("rejected")).then().body("status", is("REJECTED"));
        assertEquals(1, outbox("rejected", ids.get("rejected")));
    }

    // ---------- sponsor independence, per project

    @Test
    @Order(20)
    void theOwnersOrganisationAloneFundsTheProject() {
        send(ContributionEventConsumer.PROFILE, TestSupport.profileEvent("membership-changed", """
                {"organisationId":"%s","personId":"%s","role":"OWNER","status":"ACTIVE"}"""
                .formatted(FUNDER, OWNER.personId())));
        send(ContributionEventConsumer.REWARD, event("reward-service", "platform.reward.committed.v1", """
                {"commitmentId":"%s","projectId":"%s","funderOrganisationId":"%s","quantity":1}"""
                .formatted(UUID.randomUUID(), PROJECT, FUNDER)));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertEquals(1L, count("select count(*) from contribution.funding_ref where project_id = ?1", PROJECT));
            assertEquals(1L, count("select count(*) from contribution.organisation_member_ref where person_id = ?1",
                    OWNER.personId()));
        });
    }

    @Test
    @Order(21)
    @TestSecurity(user = "a-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void theSponsorCannotAttestAlone() {
        decide(ids.get("funded"), attest()).statusCode(403).body("code", is("VERIFIER_NOT_ELIGIBLE"))
                .body("detail", containsString("funded by your organisation"));
    }

    @Test
    @Order(22)
    @TestSecurity(user = "a-maintainer", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void anotherVerifierOfTheProjectAttestsInstead() {
        decide(ids.get("funded"), attest()).statusCode(201).body("verifierBasis", is("SKILL_LEVEL"));
    }

    @Test
    @Order(23)
    void aSecondOrganisationAlsoFundsTheProject() {
        send(ContributionEventConsumer.REWARD, event("reward-service", "platform.reward.committed.v1", """
                {"commitmentId":"%s","projectId":"%s","funderOrganisationId":"%s","quantity":1}"""
                .formatted(UUID.randomUUID(), PROJECT, UUID.randomUUID())));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(2L,
                count("select count(*) from contribution.funding_ref where project_id = ?1", PROJECT)));
    }

    // ---------- level cap

    @Test
    @Order(30)
    void theOwnerReachesDemonstrated() {
        send(ContributionEventConsumer.SKILL, skillLevel(OWNER, "ESTABLISHED"));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(1L, count(
                "select count(*) from contribution.skill_level_ref where person_id = ?1", OWNER.personId())));
    }

    @Test
    @Order(31)
    @TestSecurity(user = "a-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void contributionsToAnUnvettedOrganisationsProjectStayAtLevelOne() {
        // with a skill level the owner may decide there (a new version would be needed to see it before the
        // eligibility cache expires; deciding always checks afresh)
        decide(ids.get("capped"), attest()).statusCode(403).body("code", is("VERIFIER_NOT_ELIGIBLE"))
                .body("detail", containsString("not vetted"));
    }

    // ---------- reciprocity

    @Test
    @Order(40)
    @TestSecurity(user = "a-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void theOwnerContributesToTheDevelopersProject() {
        ids.put("owners", submit(DEV_PROJECT, "The owner's work", null, true));
    }

    @Test
    @Order(41)
    @TestSecurity(user = "a-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void theDeveloperAttestsTheOwner() {
        decide(ids.get("owners"), attest()).statusCode(201).body("verifierBasis", is("VETTED_PROJECT_OWNER"));
    }

    @Test
    @Order(42)
    @TestSecurity(user = "a-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void aFourthMutualAttestationIsAcceptedButFlagged() {
        // owner -> dev: "first" and "outcome"; dev -> owner: "owners"; this one is the fourth
        decide(ids.get("reciprocal"), attest()).statusCode(201);
        assertEquals(1, outbox("integrity-flag-raised", ids.get("reciprocal")));
        assertEquals(1L, count("select count(*) from contribution.attestation where contribution_id = ?1 "
                + "and not counts_for_skills", UUID.fromString(ids.get("reciprocal"))));
        given().when().get("/api/v1/contributions/" + ids.get("reciprocal")).then().statusCode(200)
                .body("status", is("VERIFIED")).body("openFlags", hasSize(1))
                .body("openFlags[0].kind", is("RECIPROCITY")).body("openFlags[0].detail", nullValue());
    }

    @Test
    @Order(43)
    @TestSecurity(user = "a-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void theContributorDoesNotSeeTheFlag() {
        given().when().get("/api/v1/contributions/" + ids.get("reciprocal")).then().body("openFlags", hasSize(0));
    }

    @Test
    @Order(44)
    @TestSecurity(user = "a-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void flagsAreForModerators() {
        given().when().get("/api/v1/integrity-flags").then().statusCode(403);
    }

    @Test
    @Order(45)
    @TestSecurity(user = "a-moderator", roles = "moderator")
    void aModeratorClearsTheFlagSoTheAttestationCounts() {
        String flag = given().when().get("/api/v1/integrity-flags?status=OPEN&kind=RECIPROCITY").then()
                .statusCode(200).body("items", hasSize(1)).body("items[0].detail.attestations", is(4))
                .extract().path("items[0].id");
        given().when().get("/api/v1/contributions/" + ids.get("reciprocal")).then().statusCode(200)
                .body("openFlags[0].detail.windowDays", is(90));
        given().contentType(ContentType.JSON).body(Map.of("decision", "CLEARED", "comment", "Same team, fine"))
                .when().post("/api/v1/integrity-flags/" + flag + "/resolve").then().statusCode(200)
                .body("status", is("CLEARED"));
        given().contentType(ContentType.JSON).body(Map.of("decision", "CLEARED"))
                .when().post("/api/v1/integrity-flags/" + flag + "/resolve").then().statusCode(200);
        given().contentType(ContentType.JSON).body(Map.of("decision", "CONFIRMED"))
                .when().post("/api/v1/integrity-flags/" + flag + "/resolve").then().statusCode(400)
                .body("code", is("VALIDATION_FAILED"));
        given().contentType(ContentType.JSON).body(Map.of("decision", "CLEARED"))
                .when().post("/api/v1/integrity-flags/" + UUID.randomUUID() + "/resolve").then().statusCode(404)
                .body("code", is("INTEGRITY_FLAG_NOT_FOUND"));
        assertEquals(1, outbox("integrity-flag-cleared", ids.get("reciprocal")));
        assertEquals(0L, count("select count(*) from contribution.attestation where contribution_id = ?1 "
                + "and not counts_for_skills", UUID.fromString(ids.get("reciprocal"))));
        given().when().get("/api/v1/integrity-flags?status=OPEN&kind=RECIPROCITY").then().body("items", hasSize(0));
    }

    // ---------- disputes

    @Test
    @Order(50)
    @TestSecurity(user = "a-member", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void aProjectMemberDisputesAVerifiedRecordOnce() {
        String dispute = given().contentType(ContentType.JSON)
                .body(Map.of("reason", "This was pair work with me, not solo work")).when()
                .post("/api/v1/contributions/" + ids.get("first") + "/disputes").then().statusCode(201)
                .body("status", is("OPEN")).body("raisedBy", is(MEMBER.personId().toString()))
                .extract().path("id");
        ids.put("dispute", dispute);
        given().contentType(ContentType.JSON).body(Map.of("reason", "And again, the same complaint")).when()
                .post("/api/v1/contributions/" + ids.get("first") + "/disputes").then().statusCode(409)
                .body("code", is("DISPUTE_EXISTS"));
        given().contentType(ContentType.JSON).body(Map.of("reason", "It is not verified at all")).when()
                .post("/api/v1/contributions/" + ids.get("bare") + "/disputes").then().statusCode(409)
                .body("code", is("INVALID_CONTRIBUTION_STATE"));
        given().when().get("/api/v1/contributions/" + ids.get("first")).then().body("status", is("DISPUTED"));
        assertEquals(1, outbox("disputed", ids.get("first")));
    }

    @Test
    @Order(51)
    void aDismissedDisputeMakesTheRecordVerifiedAgain() {
        String resolved = event("trust-safety-service", "platform.trust-safety.dispute-resolved.v1", """
                {"caseId":"%s","disputeId":"%s","contributionId":"%s","outcome":"DISMISSED","resolvedBy":"%s"}"""
                .formatted(UUID.randomUUID(), ids.get("dispute"), ids.get("first"), UUID.randomUUID()));
        send(ContributionEventConsumer.TRUST_SAFETY, resolved);
        send(ContributionEventConsumer.TRUST_SAFETY, resolved);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertEquals(1, outbox("dispute-resolved", ids.get("first"))));
        assertEquals(1L, count("select count(*) from contribution.contribution where id = ?1 and status = 'VERIFIED'",
                UUID.fromString(ids.get("first"))));
        assertEquals(1L, count("select count(*) from contribution.dispute where id = ?1 and status = 'DISMISSED' "
                + "and case_id is not null", UUID.fromString(ids.get("dispute"))));
    }

    @Test
    @Order(52)
    @TestSecurity(user = "a-moderator", roles = "moderator")
    void aModeratorWithoutAProfileCannotRaiseADispute() {
        given().contentType(ContentType.JSON).body(Map.of("reason", "Raised by a staff account")).when()
                .post("/api/v1/contributions/" + ids.get("first") + "/disputes").then().statusCode(403);
    }

    // ---------- erasure

    @Test
    @Order(60)
    void anErasedVerifiersAttestationsStayUnderAPseudonym() {
        UUID maintainer = MAINTAINER.personId();
        assertEquals(2L, count("select count(*) from contribution.attestation where verifier_id = ?1", maintainer));
        send(ContributionEventConsumer.PROFILE, TestSupport.profileEvent("person-erased", """
                {"personId":"%s"}""".formatted(maintainer)));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(0L,
                count("select count(*) from contribution.attestation where verifier_id = ?1", maintainer)));
        assertEquals(0L, count("select count(*) from contribution.attestation a where a.contribution_id = ?1 "
                + "and a.comment is not null", UUID.fromString(ids.get("rejected"))));
        assertEquals(1L, count("select count(*) from contribution.attestation where contribution_id = ?1",
                UUID.fromString(ids.get("rejected"))));
    }

    @Test
    @Order(61)
    @TestSecurity(user = "a-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void theRecordStillShowsTheAttestation() {
        given().when().get("/api/v1/contributions/" + ids.get("funded")).then().statusCode(200)
                .body("attestation.verifierId", not(is(MAINTAINER.personId().toString())))
                .body("attestation.verifierBasis", is("SKILL_LEVEL"));
    }
}
