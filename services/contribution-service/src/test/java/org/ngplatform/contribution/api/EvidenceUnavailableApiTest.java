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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Facts repo-integration-service could not read (decided on #23, #29): the contributor sees the reason, an earlier
 * verification stays, and facts from a repository linked to another project are ignored.
 */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class EvidenceUnavailableApiTest {

    static final UUID ORG = UUID.randomUUID();
    static final UUID PROJECT = UUID.randomUUID();
    static final UUID OTHER_PROJECT = UUID.randomUUID();
    static final UUID REPO = UUID.randomUUID();
    static final long LINKED_ACCOUNT = 2002L;
    static final PersonContext OWNER = TestPersonContexts.put(TestPeople.person().build("u-owner"));
    static final PersonContext DEV = TestPersonContexts.put(TestPeople.person().build("u-dev"));

    static String contribution;
    static UUID first;
    static UUID second;

    @PersistenceUnit("contribution")
    EntityManager em;

    @Inject
    @Any
    InMemoryConnector connector;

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
                count("select count(*) from contribution.project_ref where project_id = ?1 and state = 'IN_PROGRESS'",
                        PROJECT)));
    }

    @Test
    @Order(2)
    @TestSecurity(user = "u-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void aContributionWithTwoPullRequests() {
        Map<String, Object> body = new HashMap<>(TestSupport.newContribution(PROJECT, "Two pull requests"));
        body.put("evidence", List.of(
                Map.of("kind", "PULL_REQUEST", "externalRef", "1", "repositoryId", REPO.toString()),
                Map.of("kind", "PULL_REQUEST", "externalRef", "2", "repositoryId", REPO.toString())));
        contribution = given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID()).body(body)
                .when().post("/api/v1/contributions").then().statusCode(201).extract().path("id");
        first = evidenceId("1");
        second = evidenceId("2");
    }

    @Test
    @Order(3)
    @TestSecurity(user = "u-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void theContributorSeesWhyAnItemIsNotVerified() {
        send(ContributionEventConsumer.REPO, TestSupport.evidenceUnavailable(first, REPO, PROJECT, "1",
                "INVALID_REFERENCE"));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> given().when()
                .get("/api/v1/contributions/" + contribution).then().statusCode(200)
                .body("evidence.find { it.externalRef == '1' }.unavailableReason", is("INVALID_REFERENCE"))
                .body("evidence.find { it.externalRef == '1' }.machineVerified", is(false))
                .body("evidence.find { it.externalRef == '1' }.fetchedAt", nullValue()));
        assertEquals(0L, flags(), "an unreadable item raises no mismatch flag");
    }

    @Test
    @Order(4)
    @TestSecurity(user = "u-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void aFactFromAnotherProjectsRepositoryIsIgnored() {
        String foreign = TestSupport.evidenceFetched(first, REPO, OTHER_PROJECT, "1", LINKED_ACCOUNT);
        send(ContributionEventConsumer.REPO, foreign);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(1L, TestSupport.inboxCount(em,
                idOf(foreign))));
        given().when().get("/api/v1/contributions/" + contribution).then()
                .body("evidence.find { it.externalRef == '1' }.machineVerified", is(false))
                .body("evidence.find { it.externalRef == '1' }.unavailableReason", is("INVALID_REFERENCE"));
    }

    @Test
    @Order(5)
    @TestSecurity(user = "u-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void aLaterReadClearsTheReasonAndAnEarlierVerificationStays() {
        send(ContributionEventConsumer.REPO, TestSupport.evidenceFetched(first, REPO, PROJECT, "1", LINKED_ACCOUNT));
        send(ContributionEventConsumer.REPO, TestSupport.evidenceFetched(second, REPO, PROJECT, "2", LINKED_ACCOUNT));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(1L, count(
                "select level from contribution.contribution where id = ?1", UUID.fromString(contribution))));
        given().when().get("/api/v1/contributions/" + contribution).then()
                .body("evidence.find { it.externalRef == '1' }.unavailableReason", nullValue())
                .body("evidence.find { it.externalRef == '1' }.machineVerified", is(true));

        // access is lost later: the contributor sees it, and the verification stays
        send(ContributionEventConsumer.REPO, TestSupport.evidenceUnavailable(second, REPO, PROJECT, "2",
                "ACCESS_LOST"));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> given().when()
                .get("/api/v1/contributions/" + contribution).then()
                .body("evidence.find { it.externalRef == '2' }.unavailableReason", is("ACCESS_LOST"))
                .body("evidence.find { it.externalRef == '2' }.machineVerified", is(true)));
        assertEquals(1L, count("select level from contribution.contribution where id = ?1",
                UUID.fromString(contribution)));
        assertEquals(0L, flags());
    }

    // ---- helpers

    private void send(String channel, String event) {
        connector.source(channel).send(event);
    }

    private UUID evidenceId(String ref) {
        return UUID.fromString(given().when().get("/api/v1/contributions/" + contribution).then()
                .extract().path("evidence.find { it.externalRef == '%s' }.id".formatted(ref)));
    }

    private long flags() {
        return count("select count(*) from contribution.integrity_flag where contribution_id = ?1",
                UUID.fromString(contribution));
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
