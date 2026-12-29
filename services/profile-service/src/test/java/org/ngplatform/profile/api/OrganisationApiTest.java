package org.ngplatform.profile.api;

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

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Organisations, members, access levels, the trust-safety consumer and the internal person context.
 * Each step runs as the person named in its @TestSecurity.
 */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OrganisationApiTest {

    static final UUID KEY = UUID.randomUUID();
    static String orgId;
    static String ownerId;
    static String invitationId;

    @PersistenceUnit("profile")
    EntityManager em;

    @Inject
    @Any
    InMemoryConnector connector;

    @Test
    @Order(1)
    @TestSecurity(user = "org-owner", roles = "contributor")
    @OidcSecurity(claims = @Claim(key = "name", value = "Olivia Owner"))
    void registeringMakesTheCallerOwnerAndIsIdempotent() {
        ownerId = given().when().get("/api/v1/me").then().statusCode(200).extract().path("id");
        Map<String, Object> body = Map.of("name", "Acme Labs", "type", "STARTUP", "country", "NL",
                "registrationNumber", "KVK-123");
        orgId = given().contentType(ContentType.JSON).header("Idempotency-Key", KEY).body(body)
                .when().post("/api/v1/organisations").then()
                .statusCode(201)
                .header("Location", startsWith("/api/v1/organisations/"))
                .body("status", is("PENDING_VETTING"))
                .body("accessLevel", is("BASE"))
                .extract().path("id");
        given().contentType(ContentType.JSON).header("Idempotency-Key", KEY).body(body)
                .when().post("/api/v1/organisations").then().body("id", is(orgId));
        given().when().get("/api/v1/me/organisations").then().statusCode(200)
                .body("items.organisationId", hasItem(orgId)).body("items[0].role", is("OWNER"));
        assertEquals(1, TestSupport.outboxCount(em, "platform.profile.organisation-registered.v1",
                UUID.fromString(orgId)));
    }

    @Test
    @Order(2)
    void visitorsSeeTheSummaryOnly() {
        given().when().get("/api/v1/organisations/" + orgId).then().statusCode(200)
                .body("name", is("Acme Labs")).body("registrationNumber", nullValue()).body("version", nullValue());
    }

    @Test
    @Order(3)
    @TestSecurity(user = "org-outsider", roles = "contributor")
    void onlyOwnersUpdate() {
        given().when().get("/api/v1/me").then().statusCode(200);
        given().contentType(ContentType.JSON).header("If-Match", "\"0\"").body(Map.of("name", "Hijacked"))
                .when().patch("/api/v1/organisations/" + orgId).then().statusCode(403).body("code", is("FORBIDDEN"));
    }

    @Test
    @Order(4)
    @TestSecurity(user = "org-owner", roles = "contributor")
    void ownerInvitesByEmailAndCannotLeaveAsLastOwner() {
        invitationId = given().contentType(ContentType.JSON)
                .body(Map.of("email", "Ines@Example.org", "role", "MEMBER"))
                .when().post("/api/v1/organisations/" + orgId + "/members").then()
                .statusCode(201).body("status", is("INVITED")).extract().path("id");
        given().contentType(ContentType.JSON).body(Map.of("email", "ines@example.org", "role", "MEMBER"))
                .when().post("/api/v1/organisations/" + orgId + "/members").then()
                .statusCode(409).body("code", is("MEMBERSHIP_EXISTS"));
        given().when().delete("/api/v1/organisations/" + orgId + "/members/" + ownerId).then()
                .statusCode(409).body("code", is("LAST_OWNER"));
    }

    @Test
    @Order(5)
    @TestSecurity(user = "org-invitee", roles = "contributor")
    @OidcSecurity(claims = @Claim(key = "email", value = "ines@example.org"))
    void inviteeAcceptsWithMatchingEmail() {
        given().when().get("/api/v1/me").then().statusCode(200);
        given().when().post("/api/v1/me/invitations/" + invitationId + "/accept").then()
                .statusCode(200).body("status", is("ACTIVE"));
        given().when().get("/api/v1/organisations/" + orgId + "/members").then()
                .statusCode(200).body("items.role", hasItem("MEMBER"));
    }

    @Test
    @Order(6)
    @TestSecurity(user = "org-admin", roles = {"contributor", "platform-admin"})
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void accessLevelNeedsVetting() {
        given().when().get("/api/v1/me").then().statusCode(200);
        given().contentType(ContentType.JSON).body(Map.of("level", "FUNDED", "reason", "Funded pilot"))
                .when().put("/api/v1/organisations/" + orgId + "/access-level").then()
                .statusCode(409).body("code", is("ORGANISATION_NOT_VETTED"));
    }

    @Test
    @Order(7)
    void vettingEventIsHandledOnce() {
        String event = TestSupport.trustSafetyEvent("organisation-vetted",
                "{\"organisationId\":\"" + orgId + "\",\"decision\":\"VETTED\",\"caseId\":\"" + UUID.randomUUID() + "\"}");
        connector.source("profile-trust-safety-events").send(event);
        connector.source("profile-trust-safety-events").send(event);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                given().when().get("/api/v1/organisations/" + orgId).then().body("status", is("VETTED")));
        assertEquals(1, TestSupport.outboxCount(em, "platform.profile.organisation-changed.v1", UUID.fromString(orgId)));
    }

    @Test
    @Order(8)
    @TestSecurity(user = "org-admin", roles = {"contributor", "platform-admin"})
    void accessLevelNeedsStepUp() {
        given().contentType(ContentType.JSON).body(Map.of("level", "FUNDED", "reason", "Funded pilot"))
                .when().put("/api/v1/organisations/" + orgId + "/access-level").then()
                .statusCode(401).body("code", is("STEP_UP_REQUIRED"));
    }

    @Test
    @Order(9)
    @TestSecurity(user = "org-admin", roles = {"contributor", "platform-admin"})
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void adminGrantsAccessLevel() {
        given().contentType(ContentType.JSON).body(Map.of("level", "FUNDED", "reason", "Funded pilot"))
                .when().put("/api/v1/organisations/" + orgId + "/access-level").then()
                .statusCode(200).body("level", is("FUNDED")).body("source", is("MANUAL"));
    }

    @Test
    @Order(10)
    @TestSecurity(user = "profile-client", roles = "service")
    void internalContextShowsRoleLevelAndVetting() {
        given().when().get("/internal/v1/people/" + ownerId + "/context").then().statusCode(200)
                .body("organisations[0].organisationId", is(orgId))
                .body("organisations[0].role", is("OWNER"))
                .body("organisations[0].level", is("FUNDED"))
                .body("organisations[0].vetted", is(true))
                .body("adultDeclaredAt", nullValue()).body("termsAcceptedAt", nullValue());
    }

    @Test
    @Order(15)
    @TestSecurity(user = "org-owner", roles = "contributor")
    void ownerDeclaresAdultAndAcceptsTerms() {
        String etag = given().when().get("/api/v1/me").then().statusCode(200).extract().header("ETag");
        given().contentType(ContentType.JSON).header("If-Match", etag)
                .body(Map.of("adultDeclared", true, "termsVersion", "2026-12"))
                .when().patch("/api/v1/me").then().statusCode(200).body("adultDeclaredAt", notNullValue());
    }

    /** trust-safety-service's identity check reads both dates from the internal context (#52, #54). */
    @Test
    @Order(16)
    @TestSecurity(user = "profile-client", roles = "service")
    void internalContextCarriesAdultDeclarationAndTerms() {
        given().when().get("/internal/v1/people/" + ownerId + "/context").then().statusCode(200)
                .body("adultDeclaredAt", notNullValue()).body("termsAcceptedAt", notNullValue());
    }

    @Test
    @Order(13)
    @TestSecurity(user = "profile-client", roles = "service")
    void internalContextBySubject() {
        given().when().get("/internal/v1/people/by-subject/org-owner/context").then().statusCode(200)
                .body("personId", is(ownerId)).body("organisations[0].role", is("OWNER"));
        given().when().get("/internal/v1/people/by-subject/nobody/context").then().statusCode(404)
                .body("code", is("PROFILE_NOT_FOUND"));
    }

    @Test
    @Order(11)
    @TestSecurity(user = "org-owner", roles = "contributor")
    void internalContextIsForServicesOnly() {
        given().when().get("/internal/v1/people/" + ownerId + "/context").then().statusCode(403);
        given().when().get("/internal/v1/people/by-subject/org-owner/context").then().statusCode(403);
    }

    @Test
    @Order(12)
    void outboxRelayPublishesEvents() {
        await().atMost(Duration.ofSeconds(10)).until(() ->
                !connector.sink("profile-events-out").received().isEmpty());
    }
}
