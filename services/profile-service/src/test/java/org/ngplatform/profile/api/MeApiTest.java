package org.ngplatform.profile.api;

import io.quarkus.hibernate.orm.PersistenceUnit;
import io.quarkus.test.common.WithTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** /api/v1/me and /api/v1/people: first sign-in, If-Match, consents, public profile, erasure with step-up. */
@QuarkusTest
@WithTestResource(KeycloakAdminStub.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class MeApiTest {

    static UUID personId;

    @PersistenceUnit("profile")
    EntityManager em;

    @Test
    @Order(1)
    @TestSecurity(user = "me-amira", roles = "contributor")
    @OidcSecurity(claims = {@Claim(key = "name", value = "Amira"), @Claim(key = "email", value = "amira@example.org")})
    void firstSignInCreatesTheProfileOnce() {
        String id = given().when().get("/api/v1/me").then()
                .statusCode(200)
                .header("ETag", "\"0\"")
                .body("displayName", is("Amira"))
                .body("status", is("ACTIVE"))
                .body("persona", is("IT_PROFESSIONAL"))
                .body("consents", empty())
                .body("roles", hasItem("contributor"))
                .extract().path("id");
        personId = UUID.fromString(id);
        given().when().get("/api/v1/me").then().statusCode(200).body("id", is(id));
        assertEquals(1, TestSupport.outboxCount(em, "platform.profile.person-registered.v1", personId));
    }

    @Test
    @Order(2)
    @TestSecurity(user = "me-amira", roles = "contributor")
    void updateNeedsCurrentIfMatch() {
        Map<String, Object> change = Map.of("headline", "Backend developer");
        given().contentType(ContentType.JSON).body(change).when().patch("/api/v1/me").then()
                .statusCode(428).contentType("application/problem+json").body("code", is("PRECONDITION_REQUIRED"));
        given().contentType(ContentType.JSON).header("If-Match", "\"7\"").body(change).when().patch("/api/v1/me")
                .then().statusCode(412).body("code", is("PRECONDITION_FAILED"));
        given().contentType(ContentType.JSON).header("If-Match", "\"0\"").body(change).when().patch("/api/v1/me")
                .then().statusCode(200).header("ETag", "\"1\"").body("headline", is("Backend developer"));
    }

    @Test
    @Order(3)
    void profileIsPrivateByDefault() {
        given().when().get("/api/v1/people/" + personId).then()
                .statusCode(404).body("code", is("PROFILE_NOT_FOUND")).body("traceId", notNullValue());
    }

    @Test
    @Order(4)
    @TestSecurity(user = "me-amira", roles = "contributor")
    void consentMakesTheProfilePublic() {
        given().contentType(ContentType.JSON)
                .body(Map.of("consents", java.util.List.of(Map.of("type", "PUBLIC_PROFILE", "granted", true))))
                .when().put("/api/v1/me/consents").then()
                .statusCode(200).body("consents.type", hasItem("PUBLIC_PROFILE"));
        assertEquals(1, TestSupport.outboxCount(em, "platform.profile.consent-changed.v1", personId));
    }

    @Test
    @Order(5)
    void publicProfileIsVisibleAfterConsent() {
        given().when().get("/api/v1/people/" + personId).then()
                .statusCode(200).body("displayName", is("Amira")).body("headline", is("Backend developer"));
    }

    @Test
    @Order(6)
    @TestSecurity(user = "me-amira", roles = "contributor")
    void erasureNeedsStepUp() {
        given().when().delete("/api/v1/me").then().statusCode(401).body("code", is("STEP_UP_REQUIRED"));
    }

    @Test
    @Order(7)
    @TestSecurity(user = "me-amira", roles = "contributor")
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void erasureWithStepUp() {
        KeycloakAdminStub.IDENTITIES.put("me-amira", """
                [{"identityProvider":"github","userId":"9007199254740993","userName":"amira"},
                 {"identityProvider":"google","userId":"not-a-number","userName":"amira@example.org"}]""");
        // without Keycloak the accounts cannot be named: nothing is erased, and the caller may try again
        KeycloakAdminStub.failWith = 500;
        try {
            given().when().delete("/api/v1/me").then().statusCode(503).body("code", is("DEPENDENCY_UNAVAILABLE"));
        } finally {
            KeycloakAdminStub.failWith = 0;
        }
        assertEquals(0, TestSupport.outboxCount(em, "platform.profile.person-erased.v1", personId));
        given().when().get("/api/v1/me").then().statusCode(200);

        given().when().delete("/api/v1/me").then().statusCode(202);
        assertEquals(1, TestSupport.outboxCount(em, "platform.profile.person-erased.v1", personId));
        String envelope = (String) io.quarkus.narayana.jta.QuarkusTransaction.requiringNew().call(() -> em.createNativeQuery("select envelope from profile.outbox where type = "
                + "'platform.profile.person-erased.v1' and subject = ?1").setParameter(1, personId.toString())
                .getSingleResult());
        assertTrue(envelope.contains("\"linkedAccountIds\":[9007199254740993]"), envelope);
        given().when().get("/api/v1/me").then().statusCode(404).body("code", is("PROFILE_NOT_FOUND"));
    }

    @Test
    @Order(8)
    void erasedProfileIsGone() {
        given().when().get("/api/v1/people/" + personId).then().statusCode(404);
    }

    @Test
    @Order(9)
    void anonymousCallerCannotReadMe() {
        given().when().get("/api/v1/me").then().statusCode(401).body("code", is("UNAUTHENTICATED"));
    }
}
