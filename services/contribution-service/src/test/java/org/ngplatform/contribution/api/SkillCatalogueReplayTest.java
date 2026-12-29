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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * SkillPublished and SkillRetired keep the skills a contribution may name (decided on #44, contract #46): unknown
 * and retired skills get SKILL_NOT_AVAILABLE; a new version may keep a skill retired since it was named.
 */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SkillCatalogueReplayTest {

    static final UUID ORG = UUID.randomUUID();
    static final UUID PROJECT = UUID.randomUUID();
    static final UUID REACT = UUID.randomUUID();
    static final UUID JQUERY = UUID.randomUUID();
    static final PersonContext CONTRIBUTOR = TestPersonContexts.put(TestPeople.person().build("sc-contributor"));

    static String contributionId;

    @PersistenceUnit("contribution")
    EntityManager em;

    @Inject
    @Any
    InMemoryConnector connector;

    void sendAndWait(String channel, String id, String envelope) {
        connector.source(channel).send(envelope);
        await().atMost(Duration.ofSeconds(10)).until(() -> TestSupport.inboxCount(em, id) == 1);
    }

    String skillEvent(String id, String event, UUID skill, int version) {
        String extra = event.equals("published") ? ",\"areaId\":\"%s\",\"type\":\"TECHNOLOGY\"".formatted(UUID.randomUUID())
                : "";
        return TestSupport.event(id, "skill-service", "platform.skill." + event + ".v1",
                "{\"skillId\":\"%s\",\"code\":\"%s\",\"taxonomyVersion\":%d%s}"
                        .formatted(skill, skill.toString().substring(0, 8), version, extra));
    }

    String skill(String event, UUID skill, int version) {
        String id = UUID.randomUUID().toString();
        sendAndWait(ContributionEventConsumer.SKILL, id, skillEvent(id, event, skill, version));
        return id;
    }

    Map<String, Object> contribution(UUID... skills) {
        Map<String, Object> body = new HashMap<>(TestSupport.newContribution(PROJECT, "Checkout in React"));
        body.put("skillIds", List.of(skills).stream().map(UUID::toString).toList());
        return body;
    }

    long retired(UUID skill) {
        return ((Number) io.quarkus.narayana.jta.QuarkusTransaction.requiringNew().call(() -> em
                .createNativeQuery("select count(*) from contribution.skill_ref where skill_id = ?1 and retired")
                .setParameter(1, skill).getSingleResult())).longValue();
    }

    @Test
    @Order(1)
    void skillsArePublishedOnce() {
        String id = UUID.randomUUID().toString();
        String envelope = skillEvent(id, "published", REACT, 7);
        sendAndWait(ContributionEventConsumer.SKILL, id, envelope);
        connector.source(ContributionEventConsumer.SKILL).send(envelope);
        skill("published", JQUERY, 8);
        String owner = UUID.randomUUID().toString();
        sendAndWait(ContributionEventConsumer.PROJECT, owner,
                TestSupport.memberAdded(owner, PROJECT, ORG, CONTRIBUTOR.personId(), "MEMBER"));
        connector.source(ContributionEventConsumer.PROJECT).send(TestSupport.stateChanged(PROJECT, ORG, "OPEN",
                "IN_PROGRESS"));
        await().atMost(Duration.ofSeconds(10)).until(() -> ((Number) io.quarkus.narayana.jta.QuarkusTransaction
                .requiringNew().call(() -> em.createNativeQuery(
                        "select count(*) from contribution.project_ref where project_id = ?1")
                        .setParameter(1, PROJECT).getSingleResult())).longValue() == 1);
        assertEquals(0, retired(REACT));
    }

    @Test
    @Order(2)
    @TestSecurity(user = "sc-contributor", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void unknownSkillsAreRefused() {
        UUID unknown = UUID.randomUUID();
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(contribution(REACT, unknown)).when().post("/api/v1/contributions").then().statusCode(422)
                .body("code", is("SKILL_NOT_AVAILABLE")).body("detail", containsString(unknown.toString()));
        contributionId = given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(contribution(REACT, JQUERY)).when().post("/api/v1/contributions").then().statusCode(201)
                .extract().path("id");
    }

    @Test
    @Order(3)
    void retiredSkillsStayRetiredWhenAnOlderEventArrivesLate() {
        skill("retired", JQUERY, 9);
        skill("published", JQUERY, 8);
        assertEquals(1, retired(JQUERY));
    }

    @Test
    @Order(4)
    @TestSecurity(user = "sc-contributor", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void retiredSkillsCanBeKeptButNotAdded() {
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(contribution(JQUERY)).when().post("/api/v1/contributions").then().statusCode(422)
                .body("code", is("SKILL_NOT_AVAILABLE"));
        String base = "/api/v1/contributions/" + contributionId;
        String etag = given().when().get(base).then().statusCode(200).extract().header("ETag");
        Map<String, Object> keep = Map.of("title", "Checkout in React, take two",
                "scope", "Moved the checkout form to React and kept the old widgets", "skillIds",
                List.of(REACT.toString(), JQUERY.toString()));
        etag = given().contentType(ContentType.JSON).header("If-Match", etag).body(keep)
                .when().post(base + "/versions").then().statusCode(200).body("currentVersion.number", is(2))
                .extract().header("ETag");
        UUID retiredOther = UUID.randomUUID();
        skillRetiredDirect(retiredOther);
        Map<String, Object> add = Map.of("title", "Checkout in React, take three",
                "scope", "Moved the checkout form to React and kept the old widgets", "skillIds",
                List.of(REACT.toString(), retiredOther.toString()));
        given().contentType(ContentType.JSON).header("If-Match", etag).body(add)
                .when().post(base + "/versions").then().statusCode(422).body("code", is("SKILL_NOT_AVAILABLE"));
    }

    void skillRetiredDirect(UUID skill) {
        TestSupport.sql(em, "insert into contribution.skill_ref (skill_id, retired, taxonomy_version) values (?1, true, 1)",
                skill);
    }
}
