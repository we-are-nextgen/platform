package org.ngplatform.repo.api;

import io.quarkus.hibernate.orm.PersistenceUnit;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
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
import org.ngplatform.repo.infrastructure.messaging.RepoEventConsumer;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class InstallationApiTest {

    static final UUID ORG = UUID.randomUUID();
    static final UUID ORG2 = UUID.randomUUID();
    static final UUID ORG3 = UUID.randomUUID();
    static final UUID SUSPENDED_ORG = UUID.randomUUID();
    static final long INSTALLER = TestSupport.githubId();
    static final long SOMEONE_ELSE = TestSupport.githubId();
    static final long MINE = TestSupport.githubId();
    static final long MINE_TOO = TestSupport.githubId();
    static final long THEIRS = TestSupport.githubId();
    static final String CHANGED = "platform.repo.installation-changed.v1";

    static final PersonContext OWNER = TestPersonContexts.put(TestPeople.person()
            .inOrganisation(ORG, "OWNER").inOrganisation(ORG2, "OWNER").inOrganisation(SUSPENDED_ORG, "OWNER")
            .build("i-owner"));
    static final PersonContext MEMBER = TestPersonContexts.put(TestPeople.person()
            .inOrganisation(ORG, "MEMBER").build("i-member"));
    static final PersonContext OTHER_OWNER = TestPersonContexts.put(TestPeople.person()
            .inOrganisation(ORG3, "OWNER").build("i-other"));

    static UUID mine;
    static UUID mineToo;

    @PersistenceUnit("repo")
    EntityManager em;

    @Inject
    @Any
    InMemoryConnector connector;

    @Test
    @Order(1)
    void installationsFromGitHub() {
        TestLinkedAccounts.ACCOUNTS.put(OWNER.personId(), Set.of(INSTALLER));
        TestLinkedAccounts.ACCOUNTS.put(MEMBER.personId(), Set.of(INSTALLER));
        TestLinkedAccounts.ACCOUNTS.put(OTHER_OWNER.personId(), Set.of(SOMEONE_ELSE));
        TestSupport.webhook("installation", UUID.randomUUID().toString(),
                TestSupport.installation("created", MINE, "owner-org", INSTALLER)).statusCode(202);
        TestSupport.webhook("installation", UUID.randomUUID().toString(),
                TestSupport.installation("created", MINE_TOO, "owner-second-org", INSTALLER)).statusCode(202);
        TestSupport.webhook("installation", UUID.randomUUID().toString(),
                TestSupport.installation("created", THEIRS, "other-org", SOMEONE_ELSE)).statusCode(202);
        connector.source(RepoEventConsumer.PROFILE).send(TestSupport.event(UUID.randomUUID().toString(),
                "profile-service", "platform.profile.organisation-changed.v1", OffsetDateTime.now(), """
                        {"organisationId":"%s","name":"Suspended","type":"STARTUP","status":"SUSPENDED"}"""
                        .formatted(SUSPENDED_ORG)));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertNotNull(id(MINE));
            assertNotNull(id(MINE_TOO));
            assertNotNull(id(THEIRS));
            assertEquals("SUSPENDED", TestSupport.scalar(em,
                    "select status from repo.organisation_ref where organisation_id = ?1", SUSPENDED_ORG));
        });
        mine = id(MINE);
        mineToo = id(MINE_TOO);
    }

    @Test
    @Order(2)
    @TestSecurity(user = "i-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void theInstallerSeesOnlyTheirUnclaimedInstallations() {
        given().queryParam("unclaimed", true).when().get("/api/v1/organisations/" + ORG + "/installations")
                .then().statusCode(200)
                .body("items.id", hasItem(mine.toString()))
                .body("items.id", hasItem(mineToo.toString()))
                .body("items.id", not(hasItem(id(THEIRS).toString())))
                .body("items.find { it.id == '%s' }.accountType".formatted(mine), is("Organization"))
                .body("items.find { it.id == '%s' }.status".formatted(mine), is("ACTIVE"));
        given().when().get("/api/v1/organisations/" + ORG + "/installations")
                .then().statusCode(200).body("items", empty());
    }

    @Test
    @Order(3)
    @TestSecurity(user = "i-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void theOwnerClaimsAndClaimingAgainChangesNothing() {
        claim(ORG, mine).statusCode(200).body("organisationId", is(ORG.toString()))
                .body("externalInstallationId", is(MINE)).body("provider", is("GITHUB"));
        claim(ORG, mine).statusCode(200).body("organisationId", is(ORG.toString()));
        assertEquals(2L, TestSupport.outboxCount(em, CHANGED, mine), "created and claimed, not claimed twice");
        given().when().get("/api/v1/organisations/" + ORG + "/installations")
                .then().statusCode(200).body("items.id", hasItem(mine.toString()));
        given().queryParam("unclaimed", true).when().get("/api/v1/organisations/" + ORG + "/installations")
                .then().statusCode(200).body("items.id", not(hasItem(mine.toString())));
    }

    @Test
    @Order(4)
    @TestSecurity(user = "i-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void aClaimedInstallationCannotMoveToAnotherOrganisation() {
        claim(ORG2, mine).statusCode(404).body("code", is("INSTALLATION_NOT_FOUND"));
        assertEquals(ORG, TestSupport.scalar(em, "select organisation_id from repo.installation where id = ?1", mine));
    }

    @Test
    @Order(5)
    @TestSecurity(user = "i-other", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void anotherOwnerCannotClaimWhatTheyDidNotInstall() {
        claim(ORG3, mineToo).statusCode(404).body("code", is("INSTALLATION_NOT_FOUND"));
        given().queryParam("unclaimed", true).when().get("/api/v1/organisations/" + ORG3 + "/installations")
                .then().statusCode(200).body("items.id", not(hasItem(mineToo.toString())));
        assertEquals(null, TestSupport.scalar(em,
                "select organisation_id from repo.installation where id = ?1", mineToo));
    }

    @Test
    @Order(6)
    @TestSecurity(user = "i-member", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void aMemberWhoIsNotOwnerIsForbidden() {
        given().when().get("/api/v1/organisations/" + ORG + "/installations")
                .then().statusCode(403).body("code", is("FORBIDDEN"));
        claim(ORG, mineToo).statusCode(403).body("code", is("FORBIDDEN"));
    }

    @Test
    @Order(7)
    @TestSecurity(user = "i-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void aSuspendedOrganisationCannotClaim() {
        claim(SUSPENDED_ORG, mineToo).statusCode(403).body("code", is("FORBIDDEN"));
    }

    @Test
    @Order(8)
    @TestSecurity(user = "i-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void anUnknownInstallationIsNotFound() {
        claim(ORG, UUID.randomUUID()).statusCode(404).body("code", is("INSTALLATION_NOT_FOUND"));
    }

    @Test
    @Order(9)
    void signingInIsRequired() {
        given().when().get("/api/v1/organisations/" + ORG + "/installations").then().statusCode(401);
        claim(ORG, mineToo).statusCode(401);
    }

    @Test
    @Order(10)
    @TestSecurity(user = "i-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void pagesFollowTheCursor() {
        claim(ORG2, mineToo).statusCode(200);
        String next = given().queryParam("limit", 1).queryParam("unclaimed", false)
                .when().get("/api/v1/organisations/" + ORG2 + "/installations")
                .then().statusCode(200).body("items.id", hasItem(mineToo.toString()))
                .extract().path("nextCursor");
        assertEquals(null, next, "one installation, one page");
        given().queryParam("cursor", "not-a-cursor").when().get("/api/v1/organisations/" + ORG2 + "/installations")
                .then().statusCode(400).body("code", is("VALIDATION_FAILED"));
    }

    @Test
    @Order(11)
    @TestSecurity(user = "i-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void operationsOfLaterStepsAreProtectedAndNotBuilt() {
        given().when().get("/api/v1/projects/" + UUID.randomUUID() + "/repositories").then().statusCode(500)
                .body("code", is("INTERNAL_ERROR")).body("detail", nullValue());
        given().contentType("application/json").body("{\"contributionId\":\"%s\",\"items\":[]}"
                        .formatted(UUID.randomUUID()))
                .when().post("/internal/v1/evidence/fetch").then().statusCode(403);
    }

    private io.restassured.response.ValidatableResponse claim(UUID organisation, UUID installation) {
        return given().when().post("/api/v1/organisations/" + organisation + "/installations/" + installation
                + "/claim").then();
    }

    private UUID id(long externalId) {
        return (UUID) TestSupport.scalar(em,
                "select id from repo.installation where external_installation_id = ?1", externalId);
    }
}
