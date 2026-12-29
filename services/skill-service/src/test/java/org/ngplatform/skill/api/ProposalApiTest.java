package org.ngplatform.skill.api;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.ngplatform.platform.security.PersonContext;
import org.ngplatform.platform.security.PlatformIdentityAugmentor;
import org.ngplatform.platform.test.TestPeople;
import org.ngplatform.platform.test.TestPersonContexts;

import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;

/** The proposal queue (LLD 23.4): contributors propose, taxonomy curators accept, merge or reject. */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ProposalApiTest {

    static final String RUN = UUID.randomUUID().toString().substring(0, 8);
    static final PersonContext CURATOR = TestPersonContexts.put(TestPeople.person().build("p-curator"));
    static final PersonContext DEV = TestPersonContexts.put(TestPeople.person().build("p-dev"));

    static String area;
    static String kotlin;
    static String newSkill;
    static String alias;
    static String unwanted;

    @Test
    @Order(1)
    @TestSecurity(user = "p-curator", roles = "taxonomy-curator", augmentors = PlatformIdentityAugmentor.class)
    void aTaxonomyToProposeAgainst() {
        area = given().contentType(ContentType.JSON)
                .body(Map.of("code", "languages-" + RUN, "names", Map.of("en", "Languages")))
                .when().post("/api/v1/skill-areas").then().statusCode(201).extract().path("id");
        kotlin = given().contentType(ContentType.JSON)
                .body(Map.of("code", "kotlin-" + RUN, "areaId", area, "type", "TECHNOLOGY",
                        "names", Map.of("en", "Kotlin")))
                .when().post("/api/v1/skills").then().statusCode(201).extract().path("id");
    }

    @Test
    @Order(2)
    @TestSecurity(user = "p-dev", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void contributorsProposeSkillsAndAliases() {
        newSkill = propose(Map.of("name", "Zig " + RUN, "kind", "NEW_SKILL", "areaId", area));
        alias = propose(Map.of("name", "KT " + RUN, "kind", "ALIAS", "aliasOf", kotlin));
        unwanted = propose(Map.of("name", "Typing fast " + RUN, "kind", "NEW_SKILL", "note", "I am quick"));

        given().contentType(ContentType.JSON).body(Map.of("name", "KOTLIN-" + RUN, "kind", "NEW_SKILL"))
                .when().post("/api/v1/skill-proposals").then().statusCode(409).body("code", is("ALIAS_EXISTS"));
        given().contentType(ContentType.JSON).body(Map.of("name", "Other " + RUN, "kind", "ALIAS"))
                .when().post("/api/v1/skill-proposals").then().statusCode(400).body("code", is("VALIDATION_FAILED"));
        given().contentType(ContentType.JSON)
                .body(Map.of("name", "Other " + RUN, "kind", "ALIAS", "aliasOf", UUID.randomUUID().toString()))
                .when().post("/api/v1/skill-proposals").then().statusCode(404).body("code", is("SKILL_NOT_FOUND"));
        given().when().get("/api/v1/skill-proposals").then().statusCode(403);
    }

    @Test
    @Order(3)
    @TestSecurity(user = "p-curator", roles = "taxonomy-curator", augmentors = PlatformIdentityAugmentor.class)
    void curatorsSeeTheOpenQueue() {
        given().when().get("/api/v1/skill-proposals?status=OPEN&limit=100").then().statusCode(200)
                .body("items.id", hasItems(newSkill, alias, unwanted))
                .body("items.find { it.id == '%s' }.proposedBy".formatted(newSkill), is(DEV.personId().toString()));
    }

    @Test
    @Order(4)
    @TestSecurity(user = "p-curator", roles = "taxonomy-curator", augmentors = PlatformIdentityAugmentor.class)
    void acceptingCreatesTheSkillOnce() {
        String skill = given().contentType(ContentType.JSON)
                .body(Map.of("code", "zig-" + RUN, "type", "TECHNOLOGY", "names", Map.of("en", "Zig"),
                        "areaId", area))
                .when().post("/api/v1/skill-proposals/" + newSkill + "/accept").then().statusCode(200)
                .body("code", is("zig-" + RUN)).extract().path("id");
        given().when().get("/api/v1/skills/" + skill).then().statusCode(200);
        given().contentType(ContentType.JSON)
                .body(Map.of("code", "zig2-" + RUN, "type", "TECHNOLOGY", "names", Map.of("en", "Zig"),
                        "areaId", area))
                .when().post("/api/v1/skill-proposals/" + newSkill + "/accept").then().statusCode(409)
                .body("code", is("INVALID_PROPOSAL_STATE"));
        given().when().get("/api/v1/skill-proposals?status=ACCEPTED&limit=100").then()
                .body("items.find { it.id == '%s' }.mergedInto".formatted(newSkill), is(skill))
                .body("items.find { it.id == '%s' }.decidedBy".formatted(newSkill), is(CURATOR.personId().toString()));
    }

    @Test
    @Order(5)
    @TestSecurity(user = "p-curator", roles = "taxonomy-curator", augmentors = PlatformIdentityAugmentor.class)
    void mergingAddsTheNameAsAnAlias() {
        given().contentType(ContentType.JSON).body(Map.of("skillId", kotlin))
                .when().post("/api/v1/skill-proposals/" + alias + "/merge").then().statusCode(200)
                .body("id", is(kotlin)).body("aliases", contains("KT " + RUN));
        given().when().get("/api/v1/skills?q=kt " + RUN).then().body("items.id", contains(kotlin));
        given().contentType(ContentType.JSON).body(Map.of("skillId", UUID.randomUUID().toString()))
                .when().post("/api/v1/skill-proposals/" + unwanted + "/merge").then().statusCode(404)
                .body("code", is("SKILL_NOT_FOUND"));
    }

    @Test
    @Order(6)
    @TestSecurity(user = "p-curator", roles = "taxonomy-curator", augmentors = PlatformIdentityAugmentor.class)
    void rejectingClosesTheProposal() {
        given().contentType(ContentType.JSON).body(Map.of("reason", "Not a skill we track"))
                .when().post("/api/v1/skill-proposals/" + unwanted + "/reject").then().statusCode(200)
                .body("status", is("REJECTED")).body("decidedBy", is(CURATOR.personId().toString()));
        given().contentType(ContentType.JSON).body(Map.of("reason", "Again"))
                .when().post("/api/v1/skill-proposals/" + unwanted + "/reject").then().statusCode(409)
                .body("code", is("INVALID_PROPOSAL_STATE"));
        given().contentType(ContentType.JSON).body(Map.of("reason", "Nope"))
                .when().post("/api/v1/skill-proposals/" + UUID.randomUUID() + "/reject").then().statusCode(404)
                .body("code", is("PROPOSAL_NOT_FOUND"));
        given().when().get("/api/v1/skill-proposals?status=OPEN&limit=100").then()
                .body("items.id", not(hasItem(unwanted)));
    }

    private String propose(Map<String, Object> body) {
        return given().contentType(ContentType.JSON).body(body).when().post("/api/v1/skill-proposals").then()
                .statusCode(201).body("status", is("OPEN")).extract().path("id");
    }

}
