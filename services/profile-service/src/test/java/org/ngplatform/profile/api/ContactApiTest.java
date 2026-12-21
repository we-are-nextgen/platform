package org.ngplatform.profile.api;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.smallrye.reactive.messaging.memory.InMemoryConnector;
import jakarta.enterprise.inject.Any;
import jakarta.inject.Inject;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

/** Recruiter contact requests and blocks with every check of LLD 23.1 (D16). */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ContactApiTest {

    static String orgId;
    static String recruiterId;
    static String candidateId;
    static String candidate2Id;
    static String requestId;
    static String blockId;

    @Inject
    @Any
    InMemoryConnector connector;

    private static Map<String, Object> request(String personId) {
        return Map.of("personId", personId, "organisationId", orgId,
                "message", "Hello, we would like to talk about a backend role.");
    }

    @Test
    @Order(1)
    @TestSecurity(user = "ct-recruiter", roles = "contributor")
    void recruiterSignsIn() {
        recruiterId = given().when().get("/api/v1/me").then().statusCode(200).extract().path("id");
    }

    @Test
    @Order(2)
    @TestSecurity(user = "ct-owner", roles = "contributor")
    void ownerRegistersTheCompanyAndInvitesTheRecruiter() {
        given().when().get("/api/v1/me").then().statusCode(200);
        orgId = given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(Map.of("name", "Talent BV", "type", "RECRUITER_COMPANY", "country", "NL"))
                .when().post("/api/v1/organisations").then().statusCode(201).extract().path("id");
        given().contentType(ContentType.JSON).body(Map.of("personId", recruiterId, "role", "RECRUITER"))
                .when().post("/api/v1/organisations/" + orgId + "/members").then().statusCode(201);
        connector.source("profile-trust-safety-events").send(TestSupport.trustSafetyEvent("organisation-vetted",
                "{\"organisationId\":\"" + orgId + "\",\"decision\":\"VETTED\",\"caseId\":\"" + UUID.randomUUID() + "\"}"));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                given().when().get("/api/v1/organisations/" + orgId).then().body("status", is("VETTED")));
    }

    @Test
    @Order(3)
    @TestSecurity(user = "ct-recruiter", roles = "contributor")
    void recruiterAcceptsTheRole() {
        String invitation = given().when().get("/api/v1/me").then().statusCode(200)
                .extract().path("organisations[0].membershipId");
        given().when().post("/api/v1/me/invitations/" + invitation + "/accept").then().statusCode(200)
                .body("role", is("RECRUITER")).body("status", is("ACTIVE"));
    }

    @Test
    @Order(4)
    @TestSecurity(user = "ct-candidate", roles = "contributor")
    void candidateSignsIn() {
        candidateId = given().when().get("/api/v1/me").then().statusCode(200).extract().path("id");
    }

    @Test
    @Order(5)
    @TestSecurity(user = "ct-recruiter", roles = "contributor")
    void noContactWithoutOptIn() {
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID()).body(request(candidateId))
                .when().post("/api/v1/contact-requests").then().statusCode(403).body("code", is("CONTACT_NOT_ALLOWED"));
    }

    @Test
    @Order(6)
    @TestSecurity(user = "ct-candidate", roles = "contributor")
    void candidateOptsIn() {
        given().contentType(ContentType.JSON)
                .body(Map.of("consents", List.of(Map.of("type", "RECRUITER_VISIBILITY", "granted", true))))
                .when().put("/api/v1/me/consents").then().statusCode(200);
    }

    @Test
    @Order(7)
    @TestSecurity(user = "ct-recruiter", roles = "contributor")
    void oneRequestAtATime() {
        requestId = given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(request(candidateId)).when().post("/api/v1/contact-requests").then()
                .statusCode(201).body("status", is("PENDING")).body("organisationName", is("Talent BV"))
                .extract().path("id");
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID()).body(request(candidateId))
                .when().post("/api/v1/contact-requests").then().statusCode(409)
                .body("code", is("CONTACT_ALREADY_PENDING"));
    }

    @Test
    @Order(8)
    @TestSecurity(user = "ct-outsider", roles = "contributor")
    void othersCannotSeeTheRequest() {
        given().when().get("/api/v1/me").then().statusCode(200);
        given().when().get("/api/v1/contact-requests/" + requestId).then().statusCode(404)
                .body("code", is("CONTACT_REQUEST_NOT_FOUND"));
    }

    @Test
    @Order(9)
    @TestSecurity(user = "ct-candidate", roles = "contributor")
    void candidateDeclines() {
        given().contentType(ContentType.JSON).body(Map.of("reason", "Not looking"))
                .when().post("/api/v1/contact-requests/" + requestId + "/decline").then()
                .statusCode(200).body("status", is("DECLINED"));
    }

    @Test
    @Order(10)
    @TestSecurity(user = "ct-recruiter", roles = "contributor")
    void cooldownAfterDecline() {
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID()).body(request(candidateId))
                .when().post("/api/v1/contact-requests").then().statusCode(429)
                .body("code", is("CONTACT_COOLDOWN")).header("Retry-After", notNullValue());
    }

    @Test
    @Order(11)
    @TestSecurity(user = "ct-candidate2", roles = "contributor")
    @OidcSecurity(claims = @Claim(key = "email", value = "chris@example.org"))
    void secondCandidateOptsInAndBlocksTheCompany() {
        candidate2Id = given().when().get("/api/v1/me").then().statusCode(200).extract().path("id");
        given().contentType(ContentType.JSON)
                .body(Map.of("consents", List.of(Map.of("type", "RECRUITER_VISIBILITY", "granted", true))))
                .when().put("/api/v1/me/consents").then().statusCode(200);
        blockId = given().contentType(ContentType.JSON).body(Map.of("organisationId", orgId))
                .when().post("/api/v1/blocks").then().statusCode(201).extract().path("id");
    }

    @Test
    @Order(12)
    @TestSecurity(user = "ct-recruiter", roles = "contributor")
    void blockedCompanyCannotContact() {
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID()).body(request(candidate2Id))
                .when().post("/api/v1/contact-requests").then().statusCode(403).body("code", is("BLOCKED"));
    }

    @Test
    @Order(13)
    @TestSecurity(user = "ct-candidate2", roles = "contributor")
    void unblock() {
        given().when().get("/api/v1/me/blocks").then().statusCode(200).body("items[0].id", is(blockId));
        given().when().delete("/api/v1/blocks/" + blockId).then().statusCode(204);
    }

    @Test
    @Order(14)
    @TestSecurity(user = "ct-recruiter", roles = "contributor")
    void requestAfterUnblock() {
        requestId = given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(request(candidate2Id)).when().post("/api/v1/contact-requests").then()
                .statusCode(201).extract().path("id");
    }

    @Test
    @Order(15)
    @TestSecurity(user = "ct-candidate2", roles = "contributor")
    @OidcSecurity(claims = @Claim(key = "email", value = "chris@example.org"))
    void acceptReleasesTheChosenDetails() {
        given().contentType(ContentType.JSON)
                .body(Map.of("shareEmail", true, "links", List.of("https://github.com/chris")))
                .when().post("/api/v1/contact-requests/" + requestId + "/accept").then()
                .statusCode(200).header("Cache-Control", "no-store")
                .body("status", is("ACCEPTED")).body("releasedEmail", is("chris@example.org"))
                .body("releasedLinks[0]", is("https://github.com/chris"));
        given().when().get("/api/v1/me/contact-requests?direction=RECEIVED&status=ACCEPTED").then()
                .statusCode(200).body("items[0].id", is(requestId));
    }
}
