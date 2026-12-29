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
 * The modules of core-app run in one process and stay apart: each writes to its own schema, publishes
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

    @PersistenceUnit("contribution")
    EntityManager contribution;

    @PersistenceUnit("repo")
    EntityManager repo;

    @PersistenceUnit("skill")
    EntityManager skill;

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
    void startsWithAllModules() {
        given().when().get("/q/health/ready").then().statusCode(200).body("status", is("UP"));
        assertEquals(List.of("contribution", "profile", "project", "repo", "skill"),
                outboxes.stream().map(Outbox::context).sorted().toList());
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
    void errorTitlesOfEachModule() {
        given().when().get("/api/v1/projects/" + UUID.randomUUID()).then().statusCode(404)
                .body("code", is("PROJECT_NOT_FOUND"))
                .body("title", is("No project with this ID, or it is not visible to the caller"));
        given().when().get("/api/v1/people/" + UUID.randomUUID()).then().statusCode(404)
                .body("code", is("PROFILE_NOT_FOUND"))
                .body("title", is("No person with this ID, or the profile is not public"));
        given().when().get("/api/v1/contributions/" + UUID.randomUUID()).then().statusCode(404)
                .body("code", is("CONTRIBUTION_NOT_FOUND"))
                .body("title", is("No contribution with this ID, or it is not visible to the caller"));
        given().when().get("/api/v1/installations/" + UUID.randomUUID() + "/repositories").then().statusCode(404)
                .body("code", is("INSTALLATION_NOT_FOUND"))
                .body("title", is("No GitHub App installation with this ID"));
        given().when().get("/api/v1/skills/" + UUID.randomUUID()).then().statusCode(404)
                .body("code", is("SKILL_NOT_FOUND"))
                .body("title", is("No skill with this ID"));
    }

    /**
     * The same SanctionApplied reaches each module's queue: each records it in its own inbox, and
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
        connector.source("contribution-trust-safety-events").send(sanction);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertEquals(List.of("profile.trust-safety"), consumers(profile, eventId));
            assertEquals(List.of("project.trust-safety"), consumers(project, eventId));
            assertEquals(List.of("contribution.trust-safety"), consumers(contribution, eventId));
        });

        outboxes.forEach(o -> QuarkusTransaction.requiringNew().run(() ->
                o.publish("ModuleChecked", projectId, Map.of("module", o.context()))));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertEquals(0, unsent(profile) + unsent(project) + unsent(contribution) + unsent(repo) + unsent(skill));
            assertOnly("profile");
            assertOnly("project");
            assertOnly("contribution");
            assertOnly("repo");
            assertOnly("skill");
        });
        assertEquals(0, foreign(profile, "profile"));
        assertEquals(0, foreign(project, "project"));
        assertEquals(0, foreign(contribution, "contribution"));
        assertEquals(0, foreign(repo, "repo"));
        assertEquals(0, foreign(skill, "skill"));
    }

    /**
     * Modules meet only through events: what project published reaches contribution's queue (forwarded here, as
     * the broker would), and contribution then knows the owner as a member of the project. The project is still a
     * draft, so contribution answers PROJECT_NOT_ACTIVE, not NOT_PROJECT_MEMBER.
     */
    @Test
    @Order(7)
    void projectEventsReachContribution() {
        connector.sink("project-events-out").received()
                .forEach(m -> connector.source("contribution-project-events").send(m.getPayload()));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(1L, ((Number) tx(() -> contribution
                .createNativeQuery("select count(*) from contribution.project_member_ref where project_id = ?1 "
                        + "and role = 'OWNER' and active").setParameter(1, UUID.fromString(projectId))
                .getSingleResult())).longValue()));
    }

    @Test
    @Order(8)
    @TestSecurity(user = "core-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void contributionKnowsTheProjectTeamFromEvents() {
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(Map.of("projectId", projectId, "type", "CODE", "title", "Grouped work",
                        "scope", "Joined the contribution module to the grouped deployment",
                        "skillIds", List.of(UUID.randomUUID().toString())))
                .when().post("/api/v1/contributions").then().statusCode(409).body("code", is("PROJECT_NOT_ACTIVE"));
        given().when().get("/api/v1/me/contributions").then().statusCode(200).body("items", hasSize(0));
    }

    /** Project's events reach repo-integration's own queue too: the owner may link repositories. */
    @Test
    @Order(9)
    void projectEventsReachRepoIntegration() {
        connector.sink("project-events-out").received()
                .forEach(m -> connector.source("repo-project-events").send(m.getPayload()));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(1L, ((Number) tx(() -> repo
                .createNativeQuery("select count(*) from repo.project_member where project_id = ?1 and role = 'OWNER'")
                .setParameter(1, UUID.fromString(projectId)).getSingleResult())).longValue()));
    }

    /** GitHub's webhooks reach repo-integration in the grouped deployment; an unsigned body is refused. */
    @Test
    @Order(10)
    void gitHubWebhooksAreServed() {
        given().contentType(ContentType.JSON).header("X-GitHub-Event", "ping")
                .header("X-GitHub-Delivery", UUID.randomUUID().toString())
                .header("X-Hub-Signature-256", "sha256=" + "0".repeat(64)).body("{\"zen\":\"x\"}")
                .when().post("/webhooks/github").then().statusCode(401).body("code", is("WEBHOOK_SIGNATURE_INVALID"));
    }

    /**
     * contribution and skill meet only through events, both ways: an attestation reaches skill's queue and gives a
     * level; the SkillLevelChanged it publishes reaches contribution's queue, which keeps it for verifier eligibility.
     */
    @Test
    @Order(11)
    @TestSecurity(user = "core-curator", roles = "taxonomy-curator")
    void contributionAndSkillExchangeEvents() {
        String area = given().contentType(ContentType.JSON)
                .body(Map.of("code", "core-" + UUID.randomUUID(), "names", Map.of("en", "Core")))
                .when().post("/api/v1/skill-areas").then().statusCode(201).extract().path("id");
        String skillId = given().contentType(ContentType.JSON)
                .body(Map.of("code", "grouping-" + UUID.randomUUID(), "areaId", area, "type", "PRACTICE",
                        "names", Map.of("en", "Grouping")))
                .when().post("/api/v1/skills").then().statusCode(201).extract().path("id");

        UUID person = UUID.randomUUID();
        connector.source("skill-contribution-events").send("""
                {"specversion":"1.0","id":"%s","source":"/platform/contribution-service",
                 "type":"platform.contribution.attested.v1","time":"%s","datacontenttype":"application/json",
                 "data":{"contributionId":"%s","contributorId":"%s","projectId":"%s","verifierId":"%s","type":"CODE",
                         "level":2,"confirmedSkillIds":["%s"],"hasOutcome":false,"countsForSkills":true,
                         "attestedAt":"%s"}}
                """.formatted(UUID.randomUUID(), OffsetDateTime.now(), UUID.randomUUID(), person, projectId,
                UUID.randomUUID(), skillId, OffsetDateTime.now()));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals("DEMONSTRATED", tx(() -> skill
                .createNativeQuery("select level from skill.person_skill where person_id = ?1")
                .setParameter(1, person).getSingleResult())));

        await().atMost(Duration.ofSeconds(10)).until(() -> connector.sink("skill-events-out").received().stream()
                .anyMatch(m -> m.getPayload().toString().contains(person.toString())));
        connector.sink("skill-events-out").received().stream()
                .filter(m -> m.getPayload().toString().contains("platform.skill.level-changed.v1"))
                .forEach(m -> connector.source("contribution-skill-events").send(m.getPayload()));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals("DEMONSTRATED", tx(() -> contribution
                .createNativeQuery("select level from contribution.skill_level_ref where person_id = ?1 and skill_id = ?2")
                .setParameter(1, person).setParameter(2, UUID.fromString(skillId)).getSingleResult())));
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
                && e.path("source").asText().equals("/platform/" + service(context))));
    }

    /** A module's service name: its context, except repo-integration-service, whose context is repo. */
    static String service(String context) {
        return "repo".equals(context) ? "repo-integration-service" : context + "-service";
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
