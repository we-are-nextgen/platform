package org.ngplatform.skill.api;

import io.quarkus.hibernate.orm.PersistenceUnit;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.restassured.http.ContentType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.ngplatform.platform.security.PlatformIdentityAugmentor;
import org.ngplatform.platform.test.TestPeople;
import org.ngplatform.platform.test.TestPersonContexts;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Skill areas, skills with aliases, job roles, search and resolve (LLD 23.4; areas and job roles decided on #39). */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class TaxonomyApiTest {

    static final String RUN = UUID.randomUUID().toString().substring(0, 8);
    static final UUID TRACK = UUID.randomUUID();

    static {
        TestPersonContexts.put(TestPeople.person().build("u-curator"));
        TestPersonContexts.put(TestPeople.person().build("u-dev"));
    }

    static String area;
    static String react;
    static String vue;
    static String role;

    @PersistenceUnit("skill")
    EntityManager em;

    @Test
    @Order(1)
    @TestSecurity(user = "u-curator", roles = "taxonomy-curator", augmentors = PlatformIdentityAugmentor.class)
    void curatorsCreateSkillAreasWithAnOptionalTrack() {
        area = given().contentType(ContentType.JSON)
                .body(Map.of("code", "frontend-" + RUN, "names", Map.of("en", "Frontend")))
                .when().post("/api/v1/skill-areas").then().statusCode(201)
                .header("Location", containsString("/api/v1/skill-areas/")).header("ETag", "\"0\"")
                .body("trackId", nullValue()).body("names.en", is("Frontend")).extract().path("id");

        given().contentType(ContentType.JSON)
                .body(Map.of("code", "FRONTEND-" + RUN, "names", Map.of("en", "Again")))
                .when().post("/api/v1/skill-areas").then().statusCode(409).body("code", is("CODE_EXISTS"));
        given().contentType(ContentType.JSON).body(Map.of("code", "nameless-" + RUN, "names", Map.of("fr", "x")))
                .when().post("/api/v1/skill-areas").then().statusCode(400).body("code", is("VALIDATION_FAILED"));
    }

    @Test
    @Order(2)
    @TestSecurity(user = "u-curator", roles = "taxonomy-curator", augmentors = PlatformIdentityAugmentor.class)
    void aTrackIsSetLaterWithIfMatch() {
        given().contentType(ContentType.JSON).body(Map.of("trackId", TRACK.toString()))
                .when().patch("/api/v1/skill-areas/" + area).then().statusCode(428);
        given().contentType(ContentType.JSON).header("If-Match", "\"7\"").body(Map.of("trackId", TRACK.toString()))
                .when().patch("/api/v1/skill-areas/" + area).then().statusCode(412);
        given().contentType(ContentType.JSON).header("If-Match", "\"0\"").body(Map.of("trackId", TRACK.toString()))
                .when().patch("/api/v1/skill-areas/" + area).then().statusCode(200).header("ETag", "\"1\"")
                .body("trackId", is(TRACK.toString())).body("names.en", is("Frontend"));
        given().when().get("/api/v1/skill-areas?trackId=" + TRACK).then().statusCode(200)
                .body("items.id", contains(area));
    }

    @Test
    @Order(3)
    @TestSecurity(user = "u-curator", roles = "taxonomy-curator", augmentors = PlatformIdentityAugmentor.class)
    void curatorsCreateSkillsAndAliasesAreUniqueCaseIgnored() {
        long published = TestSupport.outboxCount(em, "platform.skill.published.v1");
        react = createSkill("react-" + RUN, "React", List.of("ReactJS-" + RUN));
        vue = createSkill("vue-" + RUN, "Vue", List.of());
        assertEquals(published + 2, TestSupport.outboxCount(em, "platform.skill.published.v1"));
        assertEquals(1, TestSupport.outboxCount(em, "platform.skill.published.v1", react));

        // an alias that is already a code, or a code that is already an alias, whatever the case
        skillBody("x-" + RUN, List.of("REACT-" + RUN)).when().post("/api/v1/skills").then().statusCode(409)
                .body("code", is("ALIAS_EXISTS"));
        skillBody("reactjs-" + RUN, List.of()).when().post("/api/v1/skills").then().statusCode(409)
                .body("code", is("ALIAS_EXISTS"));
        given().contentType(ContentType.JSON).body(Map.of("code", "y-" + RUN, "areaId", UUID.randomUUID().toString(),
                        "type", "TECHNOLOGY", "names", Map.of("en", "Y")))
                .when().post("/api/v1/skills").then().statusCode(400).body("code", is("VALIDATION_FAILED"));
    }

    @Test
    @Order(4)
    void anyoneSearchesAndAliasesFindTheirSkill() {
        given().when().get("/api/v1/skills?q=reactjs-" + RUN).then().statusCode(200)
                .body("items.id", contains(react)).body("items[0].aliases", contains("ReactJS-" + RUN));
        given().when().get("/api/v1/skills?areaId=" + area).then().statusCode(200)
                .body("items.id", contains(react, vue));
        given().when().get("/api/v1/skills?trackId=" + TRACK + "&limit=1").then().statusCode(200)
                .body("items.id", contains(react)).body("nextCursor", notNullValue());
        given().when().get("/api/v1/skills/" + react).then().statusCode(200).header("ETag", "\"0\"")
                .body("status", is("ACTIVE")).body("taxonomyVersion", notNullValue());
        given().when().get("/api/v1/skills/" + UUID.randomUUID()).then().statusCode(404)
                .body("code", is("SKILL_NOT_FOUND"));
    }

    @Test
    @Order(5)
    @TestSecurity(user = "u-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void contributorsCannotWriteTheTaxonomy() {
        skillBody("z-" + RUN, List.of()).when().post("/api/v1/skills").then().statusCode(403);
        given().contentType(ContentType.JSON).body(Map.of("code", "z-" + RUN, "names", Map.of("en", "Z")))
                .when().post("/api/v1/skill-areas").then().statusCode(403);
    }

    @Test
    @Order(6)
    @TestSecurity(user = "u-curator", roles = "taxonomy-curator", augmentors = PlatformIdentityAugmentor.class)
    void updatingASkillReplacesItsAliasesAndClearsTheCache() {
        given().contentType(ContentType.JSON).header("If-Match", "\"0\"")
                .body(Map.of("names", Map.of("en", "React.js"), "aliases", List.of("React JS " + RUN)))
                .when().patch("/api/v1/skills/" + react).then().statusCode(200).header("ETag", "\"1\"")
                .body("aliases", contains("React JS " + RUN));
        // the cached read sees the change
        given().when().get("/api/v1/skills/" + react).then().statusCode(200).body("names.en", is("React.js"));
        given().when().get("/api/v1/skills?q=reactjs-" + RUN).then().body("items", empty());
    }

    @Test
    @Order(7)
    @TestSecurity(user = "u-curator", roles = "taxonomy-curator", augmentors = PlatformIdentityAugmentor.class)
    void jobRolesBundleActiveSkills() {
        role = given().contentType(ContentType.JSON)
                .body(Map.of("code", "frontend-dev-" + RUN, "names", Map.of("en", "Frontend developer"),
                        "skillIds", List.of(react, vue, react)))
                .when().post("/api/v1/job-roles").then().statusCode(201).body("skillIds", contains(react, vue))
                .body("trackId", nullValue()).extract().path("id");
        given().contentType(ContentType.JSON)
                .body(Map.of("code", "other-" + RUN, "names", Map.of("en", "Other"),
                        "skillIds", List.of(UUID.randomUUID().toString())))
                .when().post("/api/v1/job-roles").then().statusCode(404).body("code", is("SKILL_NOT_FOUND"));
        given().contentType(ContentType.JSON)
                .body(Map.of("code", "frontend-dev-" + RUN, "names", Map.of("en", "Again"), "skillIds", List.of()))
                .when().post("/api/v1/job-roles").then().statusCode(409).body("code", is("CODE_EXISTS"));
        given().contentType(ContentType.JSON).header("If-Match", "\"0\"").body(Map.of("skillIds", List.of(vue)))
                .when().patch("/api/v1/job-roles/" + role).then().statusCode(200).body("skillIds", contains(vue))
                .body("names.en", is("Frontend developer"));
        given().when().get("/api/v1/job-roles/" + role).then().statusCode(200).header("ETag", "\"1\"");
        given().when().get("/api/v1/job-roles").then().statusCode(200).body("items.id", hasItem(role));
    }

    @Test
    @Order(8)
    @TestSecurity(user = "u-curator", roles = "taxonomy-curator", augmentors = PlatformIdentityAugmentor.class)
    void retiredSkillsStayReadableButLeaveSearchAndJobRoles() {
        given().when().post("/api/v1/skills/" + vue + "/retire").then().statusCode(200).body("status", is("RETIRED"));
        assertEquals(1, TestSupport.outboxCount(em, "platform.skill.retired.v1", vue));
        given().when().post("/api/v1/skills/" + vue + "/retire").then().statusCode(409)
                .body("code", is("SKILL_RETIRED"));
        given().contentType(ContentType.JSON).header("If-Match", "\"1\"").body(Map.of("names", Map.of("en", "V")))
                .when().patch("/api/v1/skills/" + vue).then().statusCode(409).body("code", is("SKILL_RETIRED"));
        given().when().get("/api/v1/skills?areaId=" + area).then().body("items.id", not(hasItem(vue)));
        given().when().get("/api/v1/skills?areaId=" + area + "&includeRetired=true").then()
                .body("items.id", hasItem(vue));
        given().when().get("/api/v1/skills/" + vue).then().statusCode(200).body("status", is("RETIRED"));
        given().contentType(ContentType.JSON).header("If-Match", "\"1\"").body(Map.of("skillIds", List.of(vue)))
                .when().patch("/api/v1/job-roles/" + role).then().statusCode(409).body("code", is("SKILL_RETIRED"));
    }

    @Test
    @Order(9)
    @TestSecurity(user = "svc", roles = "service")
    void servicesResolveCodesAliasesAndNames() {
        given().contentType(ContentType.JSON)
                .body(Map.of("terms", List.of("react js " + RUN, "REACT-" + RUN, "vue-" + RUN, "nothing-" + RUN)))
                .when().post("/internal/v1/skills/resolve").then().statusCode(200)
                .body("results[0].skillId", is(react)).body("results[1].skillId", is(react))
                .body("results[2].skillId", nullValue()) // retired
                .body("results[3].skillId", nullValue()).body("results[3].term", is("nothing-" + RUN));
    }

    @Test
    @Order(10)
    @TestSecurity(user = "u-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void internalEndpointsNeedTheServiceRole() {
        given().contentType(ContentType.JSON).body(Map.of("terms", List.of("x")))
                .when().post("/internal/v1/skills/resolve").then().statusCode(403);
    }

    // ---- helpers

    private String createSkill(String code, String name, List<String> aliases) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("code", code, "areaId", area, "type", "TECHNOLOGY", "names", Map.of("en", name),
                        "aliases", aliases))
                .when().post("/api/v1/skills").then().statusCode(201)
                .header("Location", containsString("/api/v1/skills/")).extract().path("id");
    }

    private io.restassured.specification.RequestSpecification skillBody(String code, List<String> aliases) {
        return given().contentType(ContentType.JSON).body(Map.of("code", code, "areaId", area, "type", "TECHNOLOGY",
                "names", Map.of("en", code), "aliases", aliases));
    }
}
