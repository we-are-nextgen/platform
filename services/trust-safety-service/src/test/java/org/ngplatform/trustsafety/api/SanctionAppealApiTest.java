package org.ngplatform.trustsafety.api;

import io.quarkus.hibernate.orm.PersistenceUnit;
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
import org.ngplatform.platform.security.PersonContext;
import org.ngplatform.platform.security.PlatformIdentityAugmentor;
import org.ngplatform.platform.test.TestPeople;
import org.ngplatform.platform.test.TestPersonContexts;
import org.ngplatform.trustsafety.application.SanctionService;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Reports open REPORT cases (scams first, a daily limit); a moderator applies sanctions with step-up; the sanctioned
 * person appeals; the applying moderator cannot review the appeal; another upholds it, which lifts the sanction.
 */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SanctionAppealApiTest {

    static final PersonContext MOD_A = TestPersonContexts.put(TestPeople.person().build("sa-mod-a"));
    static final PersonContext MOD_B = TestPersonContexts.put(TestPeople.person().build("sa-mod-b"));
    static final PersonContext REPORTER = TestPersonContexts.put(TestPeople.person().build("sa-reporter"));
    static final PersonContext OFFENDER = TestPersonContexts.put(TestPeople.person().build("sa-offender"));
    static final PersonContext OTHER = TestPersonContexts.put(TestPeople.person().build("sa-other"));
    static final UUID REPORT_KEY = UUID.randomUUID();
    static final UUID SANCTION_KEY = UUID.randomUUID();

    static UUID reportCase;
    static String warning;
    static String levelCap;

    @PersistenceUnit("trust-safety")
    EntityManager em;

    @Inject
    SanctionService sanctions;

    Map<String, Object> report(String category) {
        return Map.of("subjectType", "PERSON", "subjectId", OFFENDER.personId().toString(), "category", category,
                "detail", "Asked contributors to pay a fee for a reward");
    }

    @Test
    @Order(1)
    @TestSecurity(user = "sa-reporter", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void reportsOpenCasesAndScamsComeFirst() {
        String id = given().contentType(ContentType.JSON).header("Idempotency-Key", REPORT_KEY).body(report("SCAM"))
                .when().post("/api/v1/reports").then().statusCode(201).body("category", is("SCAM"))
                .extract().path("id");
        given().contentType(ContentType.JSON).header("Idempotency-Key", REPORT_KEY).body(report("SCAM"))
                .when().post("/api/v1/reports").then().statusCode(201).body("id", is(id));
        reportCase = TestSupport.caseOf(em, "REPORT", OFFENDER.personId());
        assertEquals("HIGH", TestSupport.value(em,
                "select priority from trust_safety.moderation_case where id = ?1", reportCase));
        for (int i = 0; i < 2; i++) {
            given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID()).body(report("SPAM"))
                    .when().post("/api/v1/reports").then().statusCode(201);
        }
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID()).body(report("SPAM"))
                .when().post("/api/v1/reports").then().statusCode(429).body("code", is("REPORT_RATE_LIMITED"))
                .header("Retry-After", org.hamcrest.Matchers.notNullValue());
    }

    @Test
    @Order(2)
    @TestSecurity(user = "sa-mod-a", roles = "moderator", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void aModeratorAppliesSanctionsWithinTheCase() {
        warning = given().contentType(ContentType.JSON).header("Idempotency-Key", SANCTION_KEY)
                .body(Map.of("type", "WARNING", "reason", "Asked for a fee")).when()
                .post("/api/v1/cases/" + reportCase + "/sanctions").then().statusCode(201)
                .body("subjectType", is("PERSON")).body("subjectId", is(OFFENDER.personId().toString()))
                .body("status", is("ACTIVE")).body("appealStatus", is("NONE")).extract().path("id");
        given().contentType(ContentType.JSON).header("Idempotency-Key", SANCTION_KEY)
                .body(Map.of("type", "WARNING", "reason", "Asked for a fee")).when()
                .post("/api/v1/cases/" + reportCase + "/sanctions").then().statusCode(201).body("id", is(warning));
        assertEquals(1, TestSupport.outboxCount(em, "platform.trust-safety.sanction-applied.v1", warning));
        levelCap = given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(Map.of("type", "LEVEL_CAP", "reason", "Until the review ends",
                        "until", OffsetDateTime.now().plusDays(30).toString())).when()
                .post("/api/v1/cases/" + reportCase + "/sanctions").then().statusCode(201).extract().path("id");
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(Map.of("type", "WARNING", "reason", "Past", "until", OffsetDateTime.now().minusDays(1).toString()))
                .when().post("/api/v1/cases/" + reportCase + "/sanctions").then().statusCode(400);
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(Map.of("type", "WARNING", "reason", "Half a subject", "subjectType", "PERSON"))
                .when().post("/api/v1/cases/" + reportCase + "/sanctions").then().statusCode(400);
    }

    @Test
    @Order(3)
    @TestSecurity(user = "sa-other", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void onlyTheSanctionedSideAppeals() {
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(Map.of("statement", "I want to appeal someone else's warning")).when()
                .post("/api/v1/sanctions/" + warning + "/appeals").then().statusCode(404)
                .body("code", is("SANCTION_NOT_FOUND"));
        given().when().get("/api/v1/me/sanctions").then().statusCode(200).body("items", hasSize(0));
    }

    @Test
    @Order(4)
    @TestSecurity(user = "sa-offender", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void theSanctionedPersonSeesAndAppeals() {
        given().when().get("/api/v1/me/sanctions").then().statusCode(200).body("items", hasSize(2))
                .body("items[0].id", is(levelCap));
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(Map.of("statement", "I never asked anyone for a fee; the messages were not mine")).when()
                .post("/api/v1/sanctions/" + warning + "/appeals").then().statusCode(201).body("status", is("OPEN"));
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID())
                .body(Map.of("statement", "A second appeal of the same warning")).when()
                .post("/api/v1/sanctions/" + warning + "/appeals").then().statusCode(409)
                .body("code", is("APPEAL_EXISTS"));
        given().when().get("/api/v1/me/sanctions").then()
                .body("items.find { it.id == '%s' }.appealStatus".formatted(warning), is("OPEN"));
    }

    @Test
    @Order(5)
    @TestSecurity(user = "sa-mod-a", roles = "moderator", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void theApplyingModeratorCannotReviewTheAppeal() {
        UUID appealCase = TestSupport.caseOf(em, "APPEAL", UUID.fromString(warning));
        given().contentType(ContentType.JSON).header("If-Match", "\"0\"").body(Map.of()).when()
                .post("/api/v1/cases/" + appealCase + "/assign").then().statusCode(403)
                .body("code", is("APPEAL_REVIEWER_NOT_ALLOWED"));
        given().contentType(ContentType.JSON).header("If-Match", "\"0\"")
                .body(Map.of("outcome", "UPHELD", "reason", "Mine")).when()
                .post("/api/v1/cases/" + appealCase + "/resolve").then().statusCode(403)
                .body("code", is("APPEAL_REVIEWER_NOT_ALLOWED"));
    }

    @Test
    @Order(6)
    @TestSecurity(user = "sa-mod-b", roles = "moderator", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void anUpheldAppealLiftsTheSanction() {
        UUID appealCase = TestSupport.caseOf(em, "APPEAL", UUID.fromString(warning));
        given().when().get("/api/v1/cases/" + appealCase).then().statusCode(200)
                .body("details.statement", is("I never asked anyone for a fee; the messages were not mine"))
                .body("details.appliedBy", is(MOD_A.personId().toString()));
        given().contentType(ContentType.JSON).header("If-Match", "\"0\"")
                .body(Map.of("outcome", "UPHELD", "reason", "The messages came from another account")).when()
                .post("/api/v1/cases/" + appealCase + "/resolve").then().statusCode(200);
        assertEquals("LIFTED", TestSupport.value(em, "select status from trust_safety.sanction where id = ?1",
                UUID.fromString(warning)));
        assertEquals("UPHELD", TestSupport.value(em, "select status from trust_safety.appeal where sanction_id = ?1",
                UUID.fromString(warning)));
        assertEquals(1, TestSupport.outboxCount(em, "platform.trust-safety.sanction-lifted.v1", warning));
    }

    @Test
    @Order(7)
    @TestSecurity(user = "sa-mod-b", roles = "moderator", augmentors = PlatformIdentityAugmentor.class)
    @OidcSecurity(claims = @Claim(key = "acr", value = "step-up"))
    void moderatorsLiftSanctionsOnce() {
        given().contentType(ContentType.JSON).body(Map.of("reason", "Review finished")).when()
                .post("/api/v1/sanctions/" + levelCap + "/lift").then().statusCode(200)
                .body("status", is("LIFTED"));
        given().contentType(ContentType.JSON).body(Map.of("reason", "Again")).when()
                .post("/api/v1/sanctions/" + levelCap + "/lift").then().statusCode(409)
                .body("code", is("INVALID_SANCTION_STATE"));
        given().contentType(ContentType.JSON).body(Map.of("reason", "Nothing")).when()
                .post("/api/v1/sanctions/" + UUID.randomUUID() + "/lift").then().statusCode(404);
    }

    @Test
    @Order(8)
    @TestSecurity(user = "sa-mod-b", roles = "moderator", augmentors = PlatformIdentityAugmentor.class)
    void liftingNeedsStepUp() {
        given().contentType(ContentType.JSON).body(Map.of("reason", "No step-up")).when()
                .post("/api/v1/sanctions/" + levelCap + "/lift").then().statusCode(401)
                .body("code", is("STEP_UP_REQUIRED"));
    }

    @Test
    @Order(9)
    void expiredSanctionsEnd() {
        UUID id = UUID.randomUUID();
        TestSupport.execute(em, """
                insert into trust_safety.sanction (id, case_id, subject_type, subject_id, type, reason, until, status,
                    applied_by, applied_at, version)
                values (?1, ?2, 'PERSON', ?3, 'REMOVAL', 'Fraud', ?4, 'ACTIVE', ?5, ?6, 0)
                """, id, reportCase, OFFENDER.personId(), OffsetDateTime.now().minusMinutes(1), MOD_A.personId(),
                OffsetDateTime.now().minusDays(7));
        sanctions.expireDue();
        assertEquals("EXPIRED", TestSupport.value(em, "select status from trust_safety.sanction where id = ?1", id));
        assertEquals(1, TestSupport.outboxCount(em, "platform.trust-safety.sanction-lifted.v1", id));
    }
}
