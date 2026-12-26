package org.ngplatform.contribution.api;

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
import org.ngplatform.contribution.infrastructure.messaging.ContributionEventConsumer;
import org.ngplatform.platform.security.PersonContext;
import org.ngplatform.platform.security.PlatformIdentityAugmentor;
import org.ngplatform.platform.test.TestPeople;
import org.ngplatform.platform.test.TestPersonContexts;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Step 3b: repository evidence matched to linked accounts (level 1 and ACCOUNT_MISMATCH), delivered rewards,
 * recruiter visibility with consent, the other read models, and erasure. Events arrive on the in-memory channels
 * and are handled once through the inbox.
 */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ReadModelsApiTest {

    static final UUID ORG = UUID.randomUUID();
    static final UUID RECRUITING_ORG = UUID.randomUUID();
    static final UUID PROJECT = UUID.randomUUID();
    static final UUID REPO = UUID.randomUUID();
    static final long LINKED_ACCOUNT = 1001L;
    static final PersonContext OWNER = TestPersonContexts.put(TestPeople.person().build("r-owner"));
    static final PersonContext DEV = TestPersonContexts.put(TestPeople.person().build("r-dev"));
    static final PersonContext RECRUITER = TestPersonContexts.put(TestPeople.person()
            .inOrganisation(RECRUITING_ORG, "RECRUITER", true).build("r-recruiter"));

    static String matched;
    static String mismatched;
    static String forRecruiters;
    static UUID firstPr;

    @PersistenceUnit("contribution")
    EntityManager em;

    @Inject
    @Any
    InMemoryConnector connector;

    void send(String channel, String event) {
        connector.source(channel).send(event);
    }

    @Test
    @Order(1)
    void aProjectToWorkOn() {
        TestLinkedAccounts.ACCOUNTS.put(DEV.personId(), Set.of(LINKED_ACCOUNT));
        send(ContributionEventConsumer.PROJECT,
                TestSupport.memberAdded(UUID.randomUUID().toString(), PROJECT, ORG, OWNER.personId(), "OWNER"));
        send(ContributionEventConsumer.PROJECT,
                TestSupport.memberAdded(UUID.randomUUID().toString(), PROJECT, ORG, DEV.personId(), "MEMBER"));
        send(ContributionEventConsumer.PROJECT, TestSupport.stateChanged(PROJECT, ORG, "OPEN", "IN_PROGRESS"));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(1L,
                count("select count(*) from contribution.project_ref where project_id = ?1", PROJECT)));
    }

    @Test
    @Order(2)
    @TestSecurity(user = "r-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void contributionsWithRepositoryEvidence() {
        matched = submit("Two pull requests", "1", "2");
        mismatched = submit("Someone else's pull request", "3");
        forRecruiters = submit("Shown to recruiters", "4");
        firstPr = UUID.fromString(given().when().get("/api/v1/contributions/" + matched).then()
                .extract().path("evidence.find { it.externalRef == '1' }.id"));
    }

    @Test
    @Order(3)
    void levelOneOnceEveryRepositoryItemMatchesALinkedAccount() {
        send(ContributionEventConsumer.REPO,
                TestSupport.evidenceFetched(firstPr, REPO, PROJECT, "1", LINKED_ACCOUNT));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(1L,
                count("select count(*) from contribution.evidence where machine_verified and contribution_id = ?1",
                        UUID.fromString(matched))));
        assertEquals(0L, level(matched), "one of two items is not enough");

        // a webhook names the item by repository and reference, without an evidence ID
        send(ContributionEventConsumer.REPO, TestSupport.evidenceFetched(null, REPO, PROJECT, "2", LINKED_ACCOUNT));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(1L, level(matched)));
        assertEquals(1, TestSupport.outboxCount(em, "platform.contribution.machine-verified.v1",
                UUID.fromString(matched)));
    }

    @Test
    @Order(4)
    void anotherAuthorRaisesOneAccountMismatchFlag() {
        UUID contribution = UUID.fromString(mismatched);
        String fetched = TestSupport.evidenceFetched(null, REPO, PROJECT, "3", 4242L);
        String refetched = TestSupport.evidenceFetched(null, REPO, PROJECT, "3", 4242L);
        send(ContributionEventConsumer.REPO, fetched);
        send(ContributionEventConsumer.REPO, fetched);
        send(ContributionEventConsumer.REPO, refetched);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertEquals(1L, TestSupport.inboxCount(em, idOf(fetched)));
            assertEquals(1L, TestSupport.inboxCount(em, idOf(refetched)));
        });
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(1L, count(
                "select count(*) from contribution.integrity_flag where kind = 'ACCOUNT_MISMATCH' and contribution_id = ?1",
                contribution)));
        assertEquals(1, TestSupport.outboxCount(em, "platform.contribution.integrity-flag-raised.v1", contribution));
        assertEquals(0L, level(mismatched));
        assertEquals(1L, count("select count(*) from contribution.evidence where not machine_verified "
                + "and matched_account = 'login-4242' and contribution_id = ?1", contribution));
    }

    @Test
    @Order(5)
    void anOutageIsRetriedNotReadAsNothingLinked() {
        TestLinkedAccounts.down = true;
        try {
            String event = TestSupport.evidenceFetched(null, REPO, PROJECT, "4", LINKED_ACCOUNT);
            send(ContributionEventConsumer.REPO, event);
            String id = idOf(event);
            await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3)).untilAsserted(() ->
                    assertEquals(0L, TestSupport.inboxCount(em, id)));
            assertEquals(0L, count("select count(*) from contribution.evidence where fetched_at is not null "
                    + "and contribution_id = ?1", UUID.fromString(forRecruiters)));
        } finally {
            TestLinkedAccounts.down = false;
        }
    }

    @Test
    @Order(6)
    @TestSecurity(user = "r-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void aDeliveredRewardBlocksWithdrawal() {
        send(ContributionEventConsumer.REWARD, TestSupport.event(UUID.randomUUID().toString(), "reward-service",
                "platform.reward.delivered.v1", """
                        {"rewardId":"%s","contributorId":"%s","contributionId":"%s","type":"VOUCHER","method":"CODE_POOL"}"""
                        .formatted(UUID.randomUUID(), DEV.personId(), matched)));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(1L, count(
                "select count(*) from contribution.contribution where reward_delivered and id = ?1",
                UUID.fromString(matched))));
        given().when().post("/api/v1/contributions/" + matched + "/withdraw").then().statusCode(409)
                .body("code", is("REWARD_ALREADY_DELIVERED"));
    }

    @Test
    @Order(7)
    @TestSecurity(user = "r-recruiter", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void recruitersNeedThePersonsConsent() {
        TestSupport.sql(em, "update contribution.contribution set status = 'VERIFIED', level = 2, visibility = "
                + "'RECRUITERS', verified_at = now() where id = ?1", UUID.fromString(forRecruiters));
        String one = "/api/v1/contributions/" + forRecruiters;
        String list = "/api/v1/people/" + DEV.personId() + "/contributions";
        given().when().get(one).then().statusCode(404);
        given().when().get(list).then().body("items", hasSize(0));

        OffsetDateTime granted = OffsetDateTime.now();
        send(ContributionEventConsumer.PROFILE, TestSupport.consent(DEV.personId(), true, granted));
        // an older event arriving late does not undo the newer one
        send(ContributionEventConsumer.PROFILE, TestSupport.consent(DEV.personId(), false, granted.minusDays(1)));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                given().when().get(one).then().statusCode(200));
        given().when().get(list).then().body("items", hasSize(1)).body("items[0].id", is(forRecruiters));
    }

    @Test
    @Order(8)
    void visitorsStillSeeOnlyPublicRecords() {
        given().when().get("/api/v1/people/" + DEV.personId() + "/contributions").then().statusCode(200)
                .body("items", hasSize(0));
    }

    @Test
    @Order(9)
    void theOtherReadModelsAreKept() {
        UUID sanction = UUID.randomUUID();
        UUID commitment = UUID.randomUUID();
        UUID skill = UUID.randomUUID();
        send(ContributionEventConsumer.PROFILE, TestSupport.profileEvent("organisation-changed", """
                {"organisationId":"%s","name":"Org","type":"STARTUP","status":"VETTED"}""".formatted(ORG)));
        send(ContributionEventConsumer.PROFILE, TestSupport.profileEvent("membership-changed", """
                {"organisationId":"%s","personId":"%s","role":"MEMBER","status":"ACTIVE"}"""
                .formatted(ORG, DEV.personId())));
        send(ContributionEventConsumer.SKILL, TestSupport.event(UUID.randomUUID().toString(), "skill-service",
                "platform.skill.level-changed.v1", """
                        {"personId":"%s","skillId":"%s","from":"DECLARED","to":"DEMONSTRATED","dated":false,
                         "verifiedCount":1,"distinctVerifiers":1}""".formatted(OWNER.personId(), skill)));
        send(ContributionEventConsumer.TRUST_SAFETY, TestSupport.event(UUID.randomUUID().toString(),
                "trust-safety-service", "platform.trust-safety.sanction-applied.v1", """
                        {"sanctionId":"%s","subjectType":"PERSON","subjectId":"%s","type":"LEVEL_CAP","reason":"Check"}"""
                        .formatted(sanction, DEV.personId())));
        send(ContributionEventConsumer.REWARD, TestSupport.event(UUID.randomUUID().toString(), "reward-service",
                "platform.reward.committed.v1", """
                        {"commitmentId":"%s","projectId":"%s","rewardOfferId":"%s","funderOrganisationId":"%s","quantity":1}"""
                        .formatted(commitment, PROJECT, UUID.randomUUID(), ORG)));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertEquals(1L, count("select count(*) from contribution.organisation_ref where status = 'VETTED' "
                    + "and organisation_id = ?1", ORG));
            assertEquals(1L, count("select count(*) from contribution.organisation_member_ref where person_id = ?1",
                    DEV.personId()));
            assertEquals(1L, count("select count(*) from contribution.skill_level_ref where level = 'DEMONSTRATED' "
                    + "and skill_id = ?1", skill));
            assertEquals(1L, count("select count(*) from contribution.sanction_ref where active and sanction_id = ?1",
                    sanction));
            assertEquals(1L, count("select count(*) from contribution.funding_ref where active and commitment_id = ?1",
                    commitment));
        });
        send(ContributionEventConsumer.TRUST_SAFETY, TestSupport.event(UUID.randomUUID().toString(),
                "trust-safety-service", "platform.trust-safety.sanction-lifted.v1", """
                        {"sanctionId":"%s","subjectType":"PERSON","subjectId":"%s","type":"LEVEL_CAP","reason":"Done",
                         "liftedAt":"%s"}""".formatted(sanction, DEV.personId(), OffsetDateTime.now())));
        send(ContributionEventConsumer.REWARD, TestSupport.event(UUID.randomUUID().toString(), "reward-service",
                "platform.reward.commitment-withdrawn.v1", """
                        {"commitmentId":"%s","projectId":"%s","rewardOfferId":"%s"}"""
                        .formatted(commitment, PROJECT, UUID.randomUUID())));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertEquals(0L, count("select count(*) from contribution.sanction_ref where active and sanction_id = ?1",
                    sanction));
            assertEquals(0L, count("select count(*) from contribution.funding_ref where active and commitment_id = ?1",
                    commitment));
        });
    }

    @Test
    @Order(10)
    void erasureAnonymisesTheRecords() {
        send(ContributionEventConsumer.PROFILE, TestSupport.profileEvent("person-erased", """
                {"personId":"%s","erasedAt":"%s"}""".formatted(DEV.personId(), OffsetDateTime.now())));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(0L, count(
                "select count(*) from contribution.contribution where contributor_id = ?1", DEV.personId())));
        UUID id = UUID.fromString(matched);
        assertEquals(1L, count("select count(*) from contribution.contribution where visibility = 'PRIVATE' "
                + "and id = ?1", id));
        assertEquals(0L, count("select count(*) from contribution.contribution_version where title <> 'Erased' "
                + "and contribution_id = ?1", id));
        assertEquals(0L, count("select count(*) from contribution.evidence where external_ref is not null "
                + "and contribution_id = ?1", id));
        assertEquals(1L, count("select count(distinct contributor_id) from contribution.contribution where id in "
                + "(?1, ?2)", id, UUID.fromString(mismatched)), "the records stay together under one pseudonym");
        for (String table : List.of("consent_ref", "organisation_member_ref", "project_member_ref")) {
            assertEquals(0L, count("select count(*) from contribution." + table + " where person_id = ?1",
                    DEV.personId()), table);
        }
    }

    private String submit(String title, String... refs) {
        Map<String, Object> body = new HashMap<>(TestSupport.newContribution(PROJECT, title));
        body.put("evidence", java.util.Arrays.stream(refs).map(r -> Map.of("kind", "PULL_REQUEST",
                "externalRef", r, "repositoryId", REPO.toString())).toList());
        return given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID()).body(body)
                .when().post("/api/v1/contributions").then().statusCode(201).extract().path("id");
    }

    private static String idOf(String event) {
        int at = event.indexOf("\"id\":\"") + 6;
        return event.substring(at, at + 36);
    }

    private long level(String contributionId) {
        return count("select level from contribution.contribution where id = ?1", UUID.fromString(contributionId));
    }

    private long count(String sql, Object... params) {
        return QuarkusTransaction.requiringNew().call(() -> {
            var q = em.createNativeQuery(sql);
            for (int i = 0; i < params.length; i++) {
                if (params[i] != null) {
                    q.setParameter(i + 1, params[i]);
                }
            }
            return ((Number) q.getSingleResult()).longValue();
        });
    }
}
