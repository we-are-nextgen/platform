package org.ngplatform.trustsafety.api;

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
import org.ngplatform.platform.security.PersonContext;
import org.ngplatform.platform.security.PlatformIdentityAugmentor;
import org.ngplatform.platform.test.TestPeople;
import org.ngplatform.platform.test.TestPersonContexts;
import org.ngplatform.trustsafety.domain.IdentityInputs;
import org.ngplatform.trustsafety.infrastructure.messaging.TrustSafetyEventConsumer;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The GitHub identity check: run by the person or on RewardHeld, a failure reviewed only on request, a moderator's
 * decision published like a check's result; an outage is 503, never a failure; PersonErased deletes the check.
 */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class IdentityCheckApiTest {

    static final PersonContext MODERATOR = TestPersonContexts.put(TestPeople.person().build("ic-moderator"));
    static final PersonContext NEWCOMER = TestPersonContexts.put(TestPeople.person().build("ic-newcomer"));
    static final PersonContext VETERAN = TestPersonContexts.put(TestPeople.person().build("ic-veteran"));
    static final PersonContext OFFLINE = TestPersonContexts.put(TestPeople.person().build("ic-offline"));
    static final PersonContext STRANGER = TestPersonContexts.put(TestPeople.person().build("ic-stranger"));
    static final UUID HELD = UUID.randomUUID();
    static final UUID DISPUTED = UUID.randomUUID();
    static final OffsetDateTime YEAR_AGO = OffsetDateTime.now().minusYears(1);

    static {
        IdentityInputs good = new IdentityInputs(YEAR_AGO, YEAR_AGO, 4242L, OffsetDateTime.now().minusYears(5), false);
        TestIdentitySources.INPUTS.put(VETERAN.personId(), good);
        TestIdentitySources.INPUTS.put(HELD, good);
        TestIdentitySources.INPUTS.put(DISPUTED, good);
        TestIdentitySources.DOWN.add(OFFLINE.personId());
    }

    @PersistenceUnit("trust-safety")
    EntityManager em;

    @Inject
    @Any
    InMemoryConnector connector;

    @Test
    @Order(1)
    @TestSecurity(user = "ic-newcomer", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void aFailedCheckGivesReasonsAndAWait() {
        given().when().get("/api/v1/identity-checks/me").then().statusCode(404)
                .body("code", is("IDENTITY_CHECK_NOT_FOUND"));
        given().contentType(ContentType.JSON).body(Map.of()).when().post("/api/v1/identity-checks").then()
                .statusCode(201).header("Cache-Control", "no-store").body("status", is("FAILED"))
                .body("provider", is("GITHUB"))
                .body("reasons", hasItems("NO_LINKED_ACCOUNT", "NO_ADULT_DECLARATION", "TERMS_NOT_ACCEPTED"))
                .body("retryAfter", notNullValue());
        assertEquals(1, TestSupport.outboxCount(em, "platform.trust-safety.identity-check-failed.v1",
                NEWCOMER.personId()));
        given().contentType(ContentType.JSON).body(Map.of()).when().post("/api/v1/identity-checks").then()
                .statusCode(429).body("code", is("IDENTITY_CHECK_COOLDOWN"));
    }

    @Test
    @Order(2)
    @TestSecurity(user = "ic-newcomer", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void theFailureGoesToAModeratorOnlyOnRequest() {
        assertEquals(null, TestSupport.caseOf(em, "IDENTITY", NEWCOMER.personId()));
        given().when().post("/api/v1/identity-checks/me/review").then().statusCode(200)
                .body("status", is("IN_REVIEW")).body("retryAfter", nullValue());
        given().when().post("/api/v1/identity-checks/me/review").then().statusCode(409)
                .body("code", is("INVALID_IDENTITY_CHECK_STATE"));
        given().contentType(ContentType.JSON).body(Map.of()).when().post("/api/v1/identity-checks").then()
                .statusCode(409).body("code", is("IDENTITY_CHECK_EXISTS"));
    }

    @Test
    @Order(3)
    @TestSecurity(user = "ic-moderator", roles = "moderator", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void aModeratorsPassIsPublished() {
        UUID c = TestSupport.caseOf(em, "IDENTITY", NEWCOMER.personId());
        given().when().get("/api/v1/cases/" + c).then().statusCode(200).body("subjectType", is("PERSON"))
                .body("details.reasons", hasItems("NO_LINKED_ACCOUNT"));
        given().contentType(ContentType.JSON).header("If-Match", "\"0\"")
                .body(Map.of("outcome", "PASSED", "reason", "Linked a GitLab account with years of history")).when()
                .post("/api/v1/cases/" + c + "/resolve").then().statusCode(200);
        assertEquals(1, TestSupport.outboxCount(em, "platform.trust-safety.identity-check-passed.v1",
                NEWCOMER.personId()));
    }

    @Test
    @Order(4)
    @TestSecurity(user = "ic-newcomer", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void thePersonSeesThePass() {
        given().when().get("/api/v1/identity-checks/me").then().statusCode(200).body("status", is("PASSED"))
                .body("reasons", hasSize(0));
    }

    @Test
    @Order(5)
    @TestSecurity(user = "ic-veteran", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void anOldLinkedAccountPassesOnce() {
        given().contentType(ContentType.JSON).body(Map.of("provider", "GITHUB")).when()
                .post("/api/v1/identity-checks").then().statusCode(201).body("status", is("PASSED"))
                .body("reasons", hasSize(0));
        given().contentType(ContentType.JSON).body(Map.of()).when().post("/api/v1/identity-checks").then()
                .statusCode(409).body("code", is("IDENTITY_CHECK_EXISTS"));
        assertEquals(4242L, ((Number) TestSupport.value(em,
                "select external_account_id from trust_safety.identity_check where person_id = ?1",
                VETERAN.personId())).longValue());
    }

    @Test
    @Order(6)
    @TestSecurity(user = "ic-offline", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void anOutageIsNeverAFailure() {
        given().contentType(ContentType.JSON).body(Map.of()).when().post("/api/v1/identity-checks").then()
                .statusCode(503).body("code", is("DEPENDENCY_UNAVAILABLE"));
        assertEquals(0, TestSupport.count(em,
                "select count(*) from trust_safety.identity_check where person_id = ?1", OFFLINE.personId()));
    }

    @Test
    @Order(7)
    void rewardHeldForIdentityRunsTheCheck() {
        String held = """
                {"rewardId":"%s","contributorId":"%s","reasons":["IDENTITY"]}""".formatted(UUID.randomUUID(), HELD);
        TestSupport.send(connector, em, TrustSafetyEventConsumer.REWARD, "reward-service", "platform.reward.held.v1", held);
        assertEquals(1, TestSupport.outboxCount(em, "platform.trust-safety.identity-check-passed.v1", HELD));
        TestSupport.send(connector, em, TrustSafetyEventConsumer.REWARD, "reward-service", "platform.reward.held.v1", held);
        assertEquals(2, TestSupport.outboxCount(em, "platform.trust-safety.identity-check-passed.v1", HELD),
                "a passed check is published again, so reward-service releases a reward it holds");
        TestSupport.send(connector, em, TrustSafetyEventConsumer.REWARD, "reward-service", "platform.reward.held.v1", """
                {"rewardId":"%s","contributorId":"%s","reasons":["DISPUTE"]}""".formatted(UUID.randomUUID(), DISPUTED));
        assertEquals(0, TestSupport.count(em,
                "select count(*) from trust_safety.identity_check where person_id = ?1", DISPUTED));
    }

    @Test
    @Order(8)
    @TestSecurity(user = "ic-stranger", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void personErasedDeletesTheCheck() {
        TestSupport.send(connector, em, TrustSafetyEventConsumer.PROFILE, "profile-service",
                "platform.profile.person-erased.v1", """
                {"personId":"%s","erasedAt":"%s","linkedAccountIds":[]}""".formatted(NEWCOMER.personId(),
                        OffsetDateTime.now()));
        assertEquals(0, TestSupport.count(em,
                "select count(*) from trust_safety.identity_check where person_id = ?1", NEWCOMER.personId()));
        UUID c = TestSupport.caseOf(em, "IDENTITY", NEWCOMER.personId());
        assertTrue(TestSupport.value(em, "select details::text from trust_safety.moderation_case where id = ?1", c)
                .toString().contains("checkId"));
        given().when().get("/api/v1/identity-checks/me").then().statusCode(404);
    }
}
