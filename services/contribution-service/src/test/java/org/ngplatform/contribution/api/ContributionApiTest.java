package org.ngplatform.contribution.api;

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
import java.util.UUID;
import java.util.stream.IntStream;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The contributor's side of LLD 23.3 against the project read model: project events arrive on the in-memory
 * channel and are handled once through the inbox, then contributions are submitted, changed and listed.
 */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ContributionApiTest {

    static final UUID ORG = UUID.randomUUID();
    static final UUID PROJECT = UUID.randomUUID();
    static final UUID PAUSED_PROJECT = UUID.randomUUID();
    static final PersonContext OWNER = TestPersonContexts.put(TestPeople.person().build("c-owner"));
    static final PersonContext CONTRIBUTOR = TestPersonContexts.put(TestPeople.person().build("c-contributor"));
    static final PersonContext PEER = TestPersonContexts.put(TestPeople.person().build("c-peer"));
    static final PersonContext OUTSIDER = TestPersonContexts.put(TestPeople.person().build("c-outsider"));
    static final PersonContext BUSY = TestPersonContexts.put(TestPeople.person().build("c-busy"));
    static final String OWNER_ADDED = UUID.randomUUID().toString();
    static final UUID KEY = UUID.randomUUID();

    static String contributionId;
    static String privateId;

    @PersistenceUnit("contribution")
    EntityManager em;

    @Inject
    @Any
    InMemoryConnector connector;

    String base() {
        return "/api/v1/contributions/" + contributionId;
    }

    void send(String event) {
        connector.source(ContributionEventConsumer.PROJECT).send(event);
    }

    @Test
    @Order(1)
    void projectEventsFillTheReadModelOnce() {
        send(TestSupport.memberAdded(OWNER_ADDED, PROJECT, ORG, OWNER.personId(), "OWNER"));
        send(TestSupport.memberAdded(OWNER_ADDED, PROJECT, ORG, OWNER.personId(), "OWNER"));
        send(TestSupport.stateChanged(PROJECT, ORG, "OPEN", "IN_PROGRESS"));
        for (PersonContext p : List.of(CONTRIBUTOR, PEER, BUSY)) {
            send(TestSupport.memberAdded(UUID.randomUUID().toString(), PROJECT, ORG, p.personId(), "MEMBER"));
        }
        send(TestSupport.memberAdded(UUID.randomUUID().toString(), PAUSED_PROJECT, ORG, CONTRIBUTOR.personId(),
                "MEMBER"));
        send(TestSupport.stateChanged(PAUSED_PROJECT, ORG, "IN_PROGRESS", "PAUSED"));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertEquals(1L, TestSupport.inboxCount(em, OWNER_ADDED));
            assertEquals(5L, count("select count(*) from contribution.project_member_ref" + ours() + " and active"));
            assertEquals(2L, count("select count(*) from contribution.project_ref" + ours()));
        });
    }

    @Test
    @Order(2)
    @TestSecurity(user = "c-contributor", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void memberSubmitsAndRetryingIsIdempotent() {
        Map<String, Object> body = new HashMap<>(TestSupport.newContribution(PROJECT, "Keyboard navigation"));
        body.put("evidence", List.of(Map.of("kind", "PULL_REQUEST", "externalRef", "42",
                "repositoryId", UUID.randomUUID().toString())));
        contributionId = given().contentType(ContentType.JSON).header("Idempotency-Key", KEY).body(body)
                .when().post("/api/v1/contributions").then().statusCode(201)
                .header("Location", startsWith("/api/v1/contributions/")).header("ETag", notNullValue())
                .body("status", is("SUBMITTED")).body("level", is(0)).body("visibility", is("PROJECT"))
                .body("currentVersion.number", is(1)).body("versionCount", is(1))
                .body("contributorId", is(CONTRIBUTOR.personId().toString()))
                .body("evidence", hasSize(1)).body("evidence[0].machineVerified", is(false))
                .extract().path("id");
        given().contentType(ContentType.JSON).header("Idempotency-Key", KEY).body(body)
                .when().post("/api/v1/contributions").then().statusCode(201).body("id", is(contributionId));
        assertEquals(1, TestSupport.outboxCount(em, "platform.contribution.submitted.v1", id()));
    }

    @Test
    @Order(3)
    @TestSecurity(user = "c-contributor", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void submissionsAreChecked() {
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(TestSupport.newContribution(PAUSED_PROJECT, "Paused work"))
                .when().post("/api/v1/contributions").then().statusCode(409).body("code", is("PROJECT_NOT_ACTIVE"));
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(TestSupport.newContribution(UUID.randomUUID(), "Unknown project"))
                .when().post("/api/v1/contributions").then().statusCode(403).body("code", is("NOT_PROJECT_MEMBER"));

        Map<String, Object> tooMany = new HashMap<>(TestSupport.newContribution(PROJECT, "Six skills"));
        tooMany.put("skillIds", IntStream.range(0, 6).mapToObj(i -> UUID.randomUUID().toString()).toList());
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID()).body(tooMany)
                .when().post("/api/v1/contributions").then().statusCode(422).body("code", is("TOO_MANY_SKILLS"));

        Map<String, Object> noRepo = new HashMap<>(TestSupport.newContribution(PROJECT, "Bad evidence"));
        noRepo.put("evidence", List.of(Map.of("kind", "COMMIT_RANGE", "externalRef", "a1b2..c3d4")));
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID()).body(noRepo)
                .when().post("/api/v1/contributions").then().statusCode(400).body("code", is("VALIDATION_FAILED"))
                .body("errors.field", hasItem("/evidence/0/repositoryId"));
    }

    @Test
    @Order(4)
    @TestSecurity(user = "c-outsider", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void outsidersCannotSubmitOrSeeProjectRecords() {
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(TestSupport.newContribution(PROJECT, "Not on the team"))
                .when().post("/api/v1/contributions").then().statusCode(403).body("code", is("NOT_PROJECT_MEMBER"));
        given().when().get(base()).then().statusCode(404).body("code", is("CONTRIBUTION_NOT_FOUND"));
        given().when().get("/api/v1/projects/" + PROJECT + "/contributions").then().statusCode(403);
    }

    @Test
    @Order(5)
    @TestSecurity(user = "c-contributor", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void newVersionNeedsIfMatchAndKeepsTheEvidence() {
        Map<String, Object> v2 = Map.of("title", "Keyboard navigation, take two",
                "scope", "Implemented keyboard navigation and focus order of the checkout form",
                "skillIds", List.of(TestSupport.SKILL_2.toString()));
        given().contentType(ContentType.JSON).body(v2).when().post(base() + "/versions").then().statusCode(428);
        given().contentType(ContentType.JSON).header("If-Match", "\"999\"").body(v2)
                .when().post(base() + "/versions").then().statusCode(412);
        String etag = given().when().get(base()).then().statusCode(200).extract().header("ETag");
        given().contentType(ContentType.JSON).header("If-Match", etag).body(v2)
                .when().post(base() + "/versions").then().statusCode(200)
                .body("currentVersion.number", is(2)).body("versionCount", is(2))
                .body("currentVersion.title", is("Keyboard navigation, take two")).body("evidence", hasSize(1));
        assertEquals(2, TestSupport.outboxCount(em, "platform.contribution.submitted.v1", id()));
    }

    @Test
    @Order(6)
    @TestSecurity(user = "c-contributor", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void evidenceJoinsTheCurrentVersionAndIsAnnounced() {
        given().contentType(ContentType.JSON)
                .body(Map.of("kind", "REVIEW", "externalRef", "42#r1", "repositoryId", UUID.randomUUID().toString()))
                .when().post(base() + "/evidence").then().statusCode(201)
                .header("Location", startsWith(base() + "/evidence/")).body("versionNumber", is(2));
        given().contentType(ContentType.JSON).body(Map.of("kind", "LINK"))
                .when().post(base() + "/evidence").then().statusCode(400);
        given().when().get(base()).then().body("evidence", hasSize(2));
        assertEquals(1, TestSupport.outboxCount(em, "platform.contribution.evidence-added.v1", id()));
    }

    @Test
    @Order(7)
    @TestSecurity(user = "c-contributor", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void contributorKeepsOneRecordPrivate() {
        privateId = given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(TestSupport.newContribution(PROJECT, "Private notes"))
                .when().post("/api/v1/contributions").then().statusCode(201).extract().path("id");
        given().contentType(ContentType.JSON).body(Map.of("visibility", "PRIVATE"))
                .when().put("/api/v1/contributions/" + privateId + "/visibility").then().statusCode(200)
                .body("visibility", is("PRIVATE"));
        given().when().get("/api/v1/me/contributions").then().statusCode(200).body("items", hasSize(2));
        given().when().get("/api/v1/me/contributions?projectId=" + PAUSED_PROJECT).then().body("items", hasSize(0));
    }

    @Test
    @Order(8)
    @TestSecurity(user = "c-peer", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void peersSeeProjectRecordsButNotPrivateOnesAndCannotChangeThem() {
        given().when().get(base()).then().statusCode(200);
        given().when().get("/api/v1/contributions/" + privateId).then().statusCode(404);
        given().when().get("/api/v1/projects/" + PROJECT + "/contributions").then().statusCode(200)
                .body("items.id", contains(contributionId));
        given().when().post(base() + "/withdraw").then().statusCode(403).body("code", is("FORBIDDEN"));
    }

    @Test
    @Order(9)
    @TestSecurity(user = "c-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void theOwnerSeesEverythingInTheProject() {
        given().when().get("/api/v1/contributions/" + privateId).then().statusCode(200);
        given().when().get("/api/v1/projects/" + PROJECT + "/contributions").then().statusCode(200)
                .body("items", hasSize(2));
        given().when().get("/api/v1/projects/" + PROJECT + "/contributions?status=WITHDRAWN").then()
                .body("items", hasSize(0));
    }

    @Test
    @Order(10)
    void visitorsSeeOnlyVerifiedPublicRecords() {
        String person = "/api/v1/people/" + CONTRIBUTOR.personId() + "/contributions";
        given().when().get(person).then().statusCode(200).body("items", hasSize(0));
        TestSupport.sql(em, "update contribution.contribution set status = 'VERIFIED', level = 2, "
                + "visibility = 'PUBLIC', verified_at = now() where id = ?1", UUID.fromString(contributionId));
        given().when().get(person).then().statusCode(200).body("items", hasSize(1))
                .body("items[0].title", is("Keyboard navigation, take two")).body("items[0].level", is(2));
    }

    @Test
    @Order(11)
    @TestSecurity(user = "c-contributor", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void withdrawingIsFinalAndAnnounced() {
        given().when().post(base() + "/withdraw").then().statusCode(200).body("status", is("WITHDRAWN"));
        given().when().post(base() + "/withdraw").then().statusCode(409).body("code", is("INVALID_CONTRIBUTION_STATE"));
        given().contentType(ContentType.JSON).body(Map.of("kind", "LINK", "url", "https://example.org/notes"))
                .when().post(base() + "/evidence").then().statusCode(409);
        assertEquals(1, TestSupport.outboxCount(em, "platform.contribution.withdrawn.v1", id()));
        given().when().get("/api/v1/people/" + CONTRIBUTOR.personId() + "/contributions").then()
                .body("items", hasSize(0));
    }

    @Test
    @Order(12)
    @TestSecurity(user = "c-busy", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void twentySubmissionsADay() {
        OffsetDateTime earlier = OffsetDateTime.now().minusHours(2);
        for (int i = 0; i < 20; i++) {
            TestSupport.sql(em, """
                    insert into contribution.contribution (id, contributor_id, project_id, type, current_version, status,
                      visibility, submitted_at, created_at, updated_at) values (?1, ?2, ?3, 'CODE', 1, 'SUBMITTED',
                      'PROJECT', ?4, ?4, ?4)""", UUID.randomUUID(), BUSY.personId(), PROJECT, earlier);
        }
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(TestSupport.newContribution(PROJECT, "One too many"))
                .when().post("/api/v1/contributions").then().statusCode(429)
                .body("code", is("SUBMISSION_RATE_LIMITED")).header("Retry-After", not(is("0")));
    }

    @Test
    @Order(13)
    void removedMembersLoseAccess() {
        send(TestSupport.memberRemoved(PROJECT, PEER.personId()));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertEquals(4L, count("select count(*) from contribution.project_member_ref" + ours() + " and active")));
    }

    @Test
    @Order(14)
    @TestSecurity(user = "c-peer", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void aFormerMemberCannotListTheProject() {
        given().when().get("/api/v1/projects/" + PROJECT + "/contributions").then().statusCode(403);
    }

    private UUID id() {
        return UUID.fromString(contributionId);
    }

    /** This class's projects only: other test classes share the database. */
    private static String ours() {
        return " where project_id in ('" + PROJECT + "', '" + PAUSED_PROJECT + "')";
    }

    private long count(String sql) {
        return io.quarkus.narayana.jta.QuarkusTransaction.requiringNew().call(() ->
                ((Number) em.createNativeQuery(sql).getSingleResult()).longValue());
    }
}
