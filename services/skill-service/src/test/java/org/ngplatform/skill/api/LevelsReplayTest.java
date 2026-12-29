package org.ngplatform.skill.api;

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
import org.ngplatform.platform.security.PersonContext;
import org.ngplatform.platform.security.PlatformIdentityAugmentor;
import org.ngplatform.platform.test.TestPeople;
import org.ngplatform.platform.test.TestPersonContexts;
import org.ngplatform.skill.application.LevelService;
import org.ngplatform.skill.infrastructure.messaging.SkillEventConsumer;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Levels from contribution events (LLD 23.4), replayed as contribution-service and profile-service publish them:
 * declared skills, attestations, reciprocity holds, rejections, withdrawals, disputes, consent, dated levels and
 * erasure. Each consumer handles a redelivered event once.
 */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class LevelsReplayTest {

    static final String RUN = UUID.randomUUID().toString().substring(0, 8);
    static final String LEVEL_CHANGED = "platform.skill.level-changed.v1";
    static final PersonContext DEV = TestPersonContexts.put(TestPeople.person().build("l-dev"));
    static final PersonContext PEER = TestPersonContexts.put(TestPeople.person().build("l-peer"));
    static final UUID V1 = UUID.randomUUID();
    static final UUID V2 = UUID.randomUUID();
    static final UUID PROJECT = UUID.randomUUID();
    static final UUID C1 = UUID.randomUUID();
    static final UUID C2 = UUID.randomUUID();
    static final UUID C3 = UUID.randomUUID();
    static final UUID C4 = UUID.randomUUID();

    static String area;
    static String java;
    static String sql;
    static String go;
    static String retired;
    static String firstAttestation;

    @PersistenceUnit("skill")
    EntityManager em;

    @Inject
    @Any
    InMemoryConnector connector;

    @Inject
    LevelService levels;

    @Test
    @Order(1)
    @TestSecurity(user = "l-curator", roles = "taxonomy-curator", augmentors = PlatformIdentityAugmentor.class)
    void aTaxonomy() {
        TestPersonContexts.put(TestPeople.person().build("l-curator"));
        area = given().contentType(ContentType.JSON)
                .body(Map.of("code", "backend-" + RUN, "names", Map.of("en", "Backend")))
                .when().post("/api/v1/skill-areas").then().statusCode(201).extract().path("id");
        java = skill("java-" + RUN);
        sql = skill("sql-" + RUN);
        go = skill("go-" + RUN);
        retired = skill("cobol-" + RUN);
        given().when().post("/api/v1/skills/" + retired + "/retire").then().statusCode(200);
    }

    @Test
    @Order(2)
    @TestSecurity(user = "l-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void peopleDeclareUpToThirtyActiveSkills() {
        given().contentType(ContentType.JSON).body(Map.of("skillIds", List.of(java, sql)))
                .when().put("/api/v1/me/skills/declared").then().statusCode(200)
                .body("skills.find { it.skillId == '%s' }.level".formatted(java), is("DECLARED"))
                .body("skills.find { it.skillId == '%s' }.declared".formatted(sql), is(true));
        assertEquals(2, TestSupport.outboxCount(em, LEVEL_CHANGED, DEV.personId()));

        List<String> many = new ArrayList<>();
        for (int i = 0; i < 31; i++) {
            many.add(UUID.randomUUID().toString());
        }
        given().contentType(ContentType.JSON).body(Map.of("skillIds", many))
                .when().put("/api/v1/me/skills/declared").then().statusCode(422)
                .body("code", is("TOO_MANY_DECLARED_SKILLS"));
        given().contentType(ContentType.JSON).body(Map.of("skillIds", List.of(java, UUID.randomUUID().toString())))
                .when().put("/api/v1/me/skills/declared").then().statusCode(404).body("code", is("SKILL_NOT_FOUND"));
        given().contentType(ContentType.JSON).body(Map.of("skillIds", List.of(java, retired)))
                .when().put("/api/v1/me/skills/declared").then().statusCode(409).body("code", is("SKILL_RETIRED"));
        given().when().get("/api/v1/me/skills").then().statusCode(200).body("skills.size()", is(2));
    }

    @Test
    @Order(3)
    @TestSecurity(user = "svc", roles = "service")
    void anAttestationDemonstratesTheSkillOnce() {
        firstAttestation = attested(C1, DEV.personId(), V1, "CODE", 2, List.of(java), true, OffsetDateTime.now());
        awaitLevel(DEV.personId(), java, "DEMONSTRATED");
        assertTrue(TestSupport.lastEvent(em, LEVEL_CHANGED, DEV.personId())
                .contains("\"from\":\"DECLARED\",\"to\":\"DEMONSTRATED\""));

        long events = TestSupport.outboxCount(em, LEVEL_CHANGED, DEV.personId());
        send(SkillEventConsumer.CONTRIBUTION, firstAttestation);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertEquals(1, TestSupport.inboxCount(em, idOf(firstAttestation))));
        assertEquals(events, TestSupport.outboxCount(em, LEVEL_CHANGED, DEV.personId()));
    }

    @Test
    @Order(4)
    @TestSecurity(user = "svc", roles = "service")
    void anAttestationUnderReciprocityReviewCountsOnceCleared() {
        String held = attested(C2, DEV.personId(), V2, "CODE", 3, List.of(java), false, OffsetDateTime.now());
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertEquals(1, TestSupport.inboxCount(em, idOf(held))));
        internal(DEV.personId()).body(levelOf(java), is("DEMONSTRATED")).body(countOf(java), is(1));

        send(SkillEventConsumer.CONTRIBUTION, TestSupport.event(UUID.randomUUID().toString(), "contribution-service",
                "platform.contribution.integrity-flag-cleared.v1", """
                        {"flagId":"%s","contributionId":"%s","contributorId":"%s"}"""
                        .formatted(UUID.randomUUID(), C2, DEV.personId())));
        awaitLevel(DEV.personId(), java, "ESTABLISHED");
        internal(DEV.personId()).body("skills.find { it.skillId == '%s' }.distinctVerifiers".formatted(java), is(2));
    }

    @Test
    @Order(5)
    void theyArePublicOnlyWithConsentAndFromDemonstrated() {
        given().when().get("/api/v1/people/" + DEV.personId() + "/skills").then().statusCode(200)
                .body("skills", empty());
        OffsetDateTime granted = OffsetDateTime.now();
        consent(DEV.personId(), true, granted);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> given().when()
                .get("/api/v1/people/" + DEV.personId() + "/skills").then()
                .body("skills.skillId", hasItem(java)).body("skills.skillId", not(hasItem(sql))));

        // a late, older revocation changes nothing
        String late = consent(DEV.personId(), false, granted.minusHours(1));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertEquals(1, TestSupport.inboxCount(em, idOf(late))));
        given().when().get("/api/v1/people/" + DEV.personId() + "/skills").then()
                .body("skills.skillId", hasItem(java));
    }

    @Test
    @Order(6)
    @TestSecurity(user = "svc", roles = "service")
    void anUpheldDisputeAndARejectionTakeTheLevelDown() {
        send(SkillEventConsumer.CONTRIBUTION, TestSupport.event(UUID.randomUUID().toString(), "contribution-service",
                "platform.contribution.dispute-resolved.v1", """
                        {"contributionId":"%s","contributorId":"%s","disputeId":"%s","outcome":"UPHELD",
                         "status":"REJECTED"}""".formatted(C2, DEV.personId(), UUID.randomUUID())));
        awaitLevel(DEV.personId(), java, "DEMONSTRATED");

        send(SkillEventConsumer.CONTRIBUTION, TestSupport.event(UUID.randomUUID().toString(), "contribution-service",
                "platform.contribution.rejected.v1", """
                        {"contributionId":"%s","contributorId":"%s","projectId":"%s"}"""
                        .formatted(C1, DEV.personId(), PROJECT)));
        awaitLevel(DEV.personId(), java, "DECLARED"); // still declared
        assertTrue(TestSupport.lastEvent(em, LEVEL_CHANGED, DEV.personId())
                .contains("\"from\":\"DEMONSTRATED\",\"to\":\"DECLARED\""));
    }

    @Test
    @Order(7)
    @TestSecurity(user = "svc", roles = "service")
    void aWithdrawnContributionLeavesNoLevelInAnUndeclaredSkill() {
        attested(C3, DEV.personId(), V1, "REVIEW", 2, List.of(go), true, OffsetDateTime.now());
        awaitLevel(DEV.personId(), go, "DEMONSTRATED");
        send(SkillEventConsumer.CONTRIBUTION, TestSupport.event(UUID.randomUUID().toString(), "contribution-service",
                "platform.contribution.withdrawn.v1", """
                        {"contributionId":"%s","contributorId":"%s","projectId":"%s"}"""
                        .formatted(C3, DEV.personId(), PROJECT)));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> internal(DEV.personId())
                .body("skills.skillId", not(hasItem(go))));
        String last = TestSupport.lastEvent(em, LEVEL_CHANGED, DEV.personId());
        assertTrue(last.contains("\"skillId\":\"" + go + "\"") && last.contains("\"to\":\"DECLARED\"")
                && last.contains("\"verifiedCount\":0"), last);
    }

    @Test
    @Order(8)
    @TestSecurity(user = "svc", roles = "service")
    void levelsWithNoNewEvidenceForTwoYearsBecomeDated() {
        attested(C4, DEV.personId(), V2, "CODE", 2, List.of(sql), true, OffsetDateTime.now().minusMonths(23));
        awaitLevel(DEV.personId(), sql, "DEMONSTRATED");
        internal(DEV.personId()).body(datedOf(sql), is(false));

        // a month passes
        QuarkusTransaction.requiringNew().run(() -> {
            em.createNativeQuery("""
                            update skill.person_skill_evidence set attested_at = attested_at - interval '2 months'
                            where contribution_id = ?1""").setParameter(1, C4).executeUpdate();
            em.createNativeQuery("""
                            update skill.person_skill set last_evidence_at = last_evidence_at - interval '2 months'
                            where person_id = ?1""").setParameter(1, DEV.personId()).executeUpdate();
        });
        assertTrue(levels.markDated(100) >= 1);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> internal(DEV.personId())
                .body(datedOf(sql), is(true)).body(levelOf(sql), is("DEMONSTRATED")));
        assertTrue(TestSupport.lastEvent(em, LEVEL_CHANGED, DEV.personId()).contains("\"dated\":true"));
    }

    @Test
    @Order(9)
    @TestSecurity(user = "svc", roles = "service")
    void erasureRemovesThePersonButKeepsOthersVerifierCounts() {
        // DEV verified two of PEER's contributions, V1 another
        UUID c5 = UUID.randomUUID();
        UUID c6 = UUID.randomUUID();
        attested(c5, PEER.personId(), DEV.personId(), "CODE", 2, List.of(java), true, OffsetDateTime.now());
        attested(c6, PEER.personId(), V1, "CODE", 2, List.of(java), true, OffsetDateTime.now());
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> internal(PEER.personId())
                .body("skills.find { it.skillId == '%s' }.distinctVerifiers".formatted(java), is(2)));

        long events = TestSupport.outboxCount(em, LEVEL_CHANGED, DEV.personId());
        send(SkillEventConsumer.PROFILE, TestSupport.event(UUID.randomUUID().toString(), "profile-service",
                "platform.profile.person-erased.v1", """
                        {"personId":"%s","erasedAt":"%s","linkedAccountIds":[]}"""
                        .formatted(DEV.personId(), OffsetDateTime.now())));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> internal(DEV.personId()).body("skills", empty()));
        assertEquals(events, TestSupport.outboxCount(em, LEVEL_CHANGED, DEV.personId()));
        assertEquals(0L, count("select count(*) from skill.person_skill_evidence where person_id = ?1 or verifier_id = ?1",
                DEV.personId()));
        assertEquals(0L, count("select count(*) from skill.consent_ref where person_id = ?1", DEV.personId()));

        // PEER keeps both verifiers once the next change recomputes the level
        attested(UUID.randomUUID(), PEER.personId(), V1, "CODE", 2, List.of(java), true, OffsetDateTime.now());
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> internal(PEER.personId())
                .body(countOf(java), is(3))
                .body("skills.find { it.skillId == '%s' }.distinctVerifiers".formatted(java), is(2))
                .body(levelOf(java), is("ESTABLISHED")));
    }

    @Test
    @Order(10)
    void theLabQueueIsReadButUnusedInWaveOne() {
        String domain = TestSupport.event(UUID.randomUUID().toString(), "learning-lab-service",
                "platform.lab.domain-published.v1", """
                        {"domainId":"%s","code":"web","names":{"en":"Web"},"trackIds":[],"version":1}"""
                        .formatted(UUID.randomUUID()));
        send(SkillEventConsumer.LAB, domain);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertEquals(1, TestSupport.inboxCount(em, idOf(domain))));
        given().when().get("/api/v1/skills/" + java).then().statusCode(200).body("escoUri", nullValue())
                .header("ETag", containsString("0"));
    }

    @Test
    @Order(11)
    @TestSecurity(user = "svc", roles = "service")
    void skillsTheTaxonomyDoesNotKnowAreSkippedNotFatal() {
        UUID person = UUID.randomUUID();
        String event = attested(UUID.randomUUID(), person, V1, "CODE", 2, List.of(UUID.randomUUID().toString(), go),
                true, OffsetDateTime.now());
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertEquals(1, TestSupport.inboxCount(em, idOf(event))));
        awaitLevel(person, go, "DEMONSTRATED");
        internal(person).body("skills.size()", is(1));
    }

    // ---- helpers

    private String skill(String code) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("code", code, "areaId", area, "type", "TECHNOLOGY", "names", Map.of("en", code)))
                .when().post("/api/v1/skills").then().statusCode(201).extract().path("id");
    }

    private String attested(UUID contribution, UUID contributor, UUID verifier, String type, int level,
                            List<String> skills, boolean counts, OffsetDateTime at) {
        String ids = String.join(",", skills.stream().map(s -> "\"" + s + "\"").toList());
        String event = TestSupport.event(UUID.randomUUID().toString(), "contribution-service",
                "platform.contribution.attested.v1", """
                        {"contributionId":"%s","contributorId":"%s","projectId":"%s","verifierId":"%s","type":"%s",
                         "level":%d,"confirmedSkillIds":[%s],"hasOutcome":false,"countsForSkills":%s,
                         "attestedAt":"%s"}"""
                        .formatted(contribution, contributor, PROJECT, verifier, type, level, ids, counts, at));
        send(SkillEventConsumer.CONTRIBUTION, event);
        return event;
    }

    private String consent(UUID person, boolean granted, OffsetDateTime at) {
        String event = TestSupport.event(UUID.randomUUID().toString(), "profile-service",
                "platform.profile.consent-changed.v1", """
                        {"personId":"%s","type":"PUBLIC_PROFILE","granted":%s,"changedAt":"%s"}"""
                        .formatted(person, granted, at));
        send(SkillEventConsumer.PROFILE, event);
        return event;
    }

    private void awaitLevel(UUID person, String skill, String level) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> internal(person).body(levelOf(skill), is(level)));
    }

    private io.restassured.response.ValidatableResponse internal(UUID person) {
        return given().when().get("/internal/v1/people/" + person + "/skills").then().statusCode(200);
    }

    private static String levelOf(String skill) {
        return "skills.find { it.skillId == '%s' }.level".formatted(skill);
    }

    private static String countOf(String skill) {
        return "skills.find { it.skillId == '%s' }.verifiedCount".formatted(skill);
    }

    private static String datedOf(String skill) {
        return "skills.find { it.skillId == '%s' }.dated".formatted(skill);
    }

    private void send(String channel, String event) {
        connector.source(channel).send(event);
    }

    private static String idOf(String event) {
        int at = event.indexOf("\"id\":\"") + 6;
        return event.substring(at, at + 36);
    }

    private long count(String sql, Object param) {
        return QuarkusTransaction.requiringNew().call(() -> ((Number) em.createNativeQuery(sql)
                .setParameter(1, param).getSingleResult()).longValue());
    }
}
