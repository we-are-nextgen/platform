package org.ngplatform.repo.api;

import io.quarkus.hibernate.orm.PersistenceUnit;
import io.quarkus.test.common.WithTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.restassured.response.ValidatableResponse;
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
import org.ngplatform.repo.application.LinkingService;
import org.ngplatform.repo.infrastructure.messaging.RepoEventConsumer;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@WithTestResource(FakeGitHub.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class LinkingApiTest {

    static final UUID ORG = UUID.randomUUID();
    static final UUID OTHER_ORG = UUID.randomUUID();
    static final UUID PROJECT = UUID.randomUUID();
    static final UUID SECOND_PROJECT = UUID.randomUUID();
    static final UUID CLOSED_PROJECT = UUID.randomUUID();
    static final UUID RECENTLY_CLOSED = UUID.randomUUID();
    static final long INSTALLER = TestSupport.githubId();
    static final long GH_INSTALLATION = TestSupport.githubId();
    static final long GH_LIMITED = TestSupport.githubId();
    static final long GH_DOWN = TestSupport.githubId();
    static final long GH_GONE = TestSupport.githubId();
    static final long R1 = TestSupport.githubId();
    static final long R2 = TestSupport.githubId();
    static final long R3 = TestSupport.githubId();
    static final long R4 = TestSupport.githubId();
    static final String LINKED = "platform.repo.linked.v1";

    static final PersonContext OWNER = TestPersonContexts.put(TestPeople.person()
            .inOrganisation(ORG, "OWNER").build("l-owner"));
    static final PersonContext MEMBER = TestPersonContexts.put(TestPeople.person()
            .inOrganisation(ORG, "MEMBER").build("l-member"));
    static final PersonContext OUTSIDER = TestPersonContexts.put(TestPeople.person().build("l-outsider"));

    static UUID installation;
    static UUID unclaimed;
    static UUID otherOrganisations;
    static UUID limited;
    static UUID down;
    static UUID gone;
    static UUID r1;
    static UUID r2;

    @PersistenceUnit("repo")
    EntityManager em;

    @Inject
    @Any
    InMemoryConnector connector;

    @Inject
    LinkingService linking;

    @Test
    @Order(1)
    void projectsAndInstallations() {
        TestLinkedAccounts.ACCOUNTS.put(OWNER.personId(), Set.of(INSTALLER));
        FakeGitHub.REPOSITORIES.put(GH_INSTALLATION, List.of(FakeGitHub.repository(R1, "acme/one", false),
                FakeGitHub.repository(R2, "acme/two", true), FakeGitHub.repository(R3, "acme/three", false),
                FakeGitHub.repository(R4, "acme/four", false)));
        FakeGitHub.REPOSITORIES.put(GH_LIMITED, List.of(FakeGitHub.repository(TestSupport.githubId(), "l/x", false)));
        FakeGitHub.LIMITED.add(GH_LIMITED);
        FakeGitHub.DOWN.add(GH_DOWN);
        FakeGitHub.GONE.add(GH_GONE);
        installation = TestSupport.installation(em, GH_INSTALLATION, ORG, INSTALLER);
        unclaimed = TestSupport.installation(em, TestSupport.githubId(), null, INSTALLER);
        otherOrganisations = TestSupport.installation(em, TestSupport.githubId(), OTHER_ORG, null);
        limited = TestSupport.installation(em, GH_LIMITED, ORG, null);
        down = TestSupport.installation(em, GH_DOWN, ORG, null);
        gone = TestSupport.installation(em, GH_GONE, ORG, null);
        for (UUID project : List.of(PROJECT, SECOND_PROJECT, CLOSED_PROJECT, RECENTLY_CLOSED)) {
            send(TestSupport.memberAdded(project, ORG, OWNER.personId(), "OWNER"));
        }
        send(TestSupport.memberAdded(PROJECT, ORG, MEMBER.personId(), "MEMBER"));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals("MEMBER", TestSupport.scalar(em,
                "select role from repo.project_member where project_id = ?1 and person_id = ?2", PROJECT,
                MEMBER.personId())));
    }

    @Test
    @Order(2)
    @TestSecurity(user = "l-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void theInstallationsRepositoriesComeFromGitHubPageByPage() {
        String next = given().queryParam("limit", 3)
                .when().get("/api/v1/installations/" + installation + "/repositories")
                .then().statusCode(200).body("items", hasSize(3))
                .body("items[0].externalRepoId", is(R1)).body("items[0].fullName", is("acme/one"))
                .body("items[0].private", is(false)).body("items[0].defaultBranch", is("main"))
                .body("items[0].linkedProjectId", nullValue()).body("items[1].private", is(true))
                .body("nextCursor", notNullValue()).extract().path("nextCursor");
        given().queryParam("limit", 3).queryParam("cursor", next)
                .when().get("/api/v1/installations/" + installation + "/repositories")
                .then().statusCode(200).body("items", hasSize(1)).body("items[0].externalRepoId", is(R4))
                .body("nextCursor", nullValue());
        assertEquals(1, FakeGitHub.MINTED.get(GH_INSTALLATION).get(), "the installation token is cached");
        assertEquals(0, FakeGitHub.REFUSED_JWTS.get(), "GitHub accepted the App's JWT");
    }

    @Test
    @Order(3)
    @TestSecurity(user = "l-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void theOwnerLinksARepositoryOnce() {
        r1 = UUID.fromString(link(PROJECT, installation, R1, true).statusCode(201)
                .body("projectId", is(PROJECT.toString())).body("installationId", is(installation.toString()))
                .body("externalRepoId", is(R1)).body("fullName", is("acme/one")).body("private", is(false))
                .body("publicEvidence", is(true)).body("status", is("LINKED")).extract().path("id"));
        // linking again only changes whether its evidence is public (decided 2026-12-29), and announces nothing
        link(PROJECT, installation, R1, false).statusCode(201).body("id", is(r1.toString()))
                .body("publicEvidence", is(false));
        assertEquals(false, TestSupport.scalar(em, "select public_evidence from repo.linked_repository where id = ?1",
                r1));
        link(PROJECT, installation, R1, true).statusCode(201).body("publicEvidence", is(true));
        assertEquals(1L, TestSupport.outboxCount(em, LINKED, r1));
        given().when().get("/api/v1/installations/" + installation + "/repositories")
                .then().statusCode(200)
                .body("items.find { it.externalRepoId == %d }.linkedProjectId".formatted(R1), is(PROJECT.toString()));
    }

    @Test
    @Order(4)
    @TestSecurity(user = "l-member", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void membersSeeTheLinksButCannotLink() {
        given().when().get("/api/v1/projects/" + PROJECT + "/repositories")
                .then().statusCode(200).body("items.id", hasItem(r1.toString()));
        link(PROJECT, installation, R2, false).statusCode(403).body("code", is("FORBIDDEN"));
        given().when().get("/api/v1/installations/" + installation + "/repositories").then().statusCode(200);
    }

    @Test
    @Order(5)
    @TestSecurity(user = "l-outsider", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void outsidersSeeNothing() {
        given().when().get("/api/v1/projects/" + PROJECT + "/repositories")
                .then().statusCode(403).body("code", is("FORBIDDEN"));
        given().when().get("/api/v1/installations/" + installation + "/repositories")
                .then().statusCode(403).body("code", is("FORBIDDEN"));
    }

    @Test
    @Order(6)
    @TestSecurity(user = "l-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void linkingIsRefusedWhenItCannotWork() {
        link(SECOND_PROJECT, installation, R1, false).statusCode(409).body("code", is("REPOSITORY_ALREADY_LINKED"));
        link(PROJECT, installation, TestSupport.githubId(), false)
                .statusCode(409).body("code", is("REPOSITORY_NOT_ACCESSIBLE"));
        link(PROJECT, unclaimed, R2, false).statusCode(409).body("code", is("INSTALLATION_NOT_CLAIMED"));
        link(PROJECT, otherOrganisations, R2, false).statusCode(404).body("code", is("INSTALLATION_NOT_FOUND"));
        link(PROJECT, UUID.randomUUID(), R2, false).statusCode(404).body("code", is("INSTALLATION_NOT_FOUND"));
        link(PROJECT, gone, R2, false).statusCode(409).body("code", is("REPOSITORY_NOT_ACCESSIBLE"));
        link(UUID.randomUUID(), installation, R2, false).statusCode(403).body("code", is("FORBIDDEN"));
        given().when().get("/api/v1/installations/" + unclaimed + "/repositories")
                .then().statusCode(409).body("code", is("INSTALLATION_NOT_CLAIMED"));
        given().when().get("/api/v1/installations/" + gone + "/repositories")
                .then().statusCode(404).body("code", is("INSTALLATION_NOT_FOUND"));
    }

    @Test
    @Order(7)
    @TestSecurity(user = "l-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void gitHubsLimitsAndOutagesAreReported() {
        given().when().get("/api/v1/installations/" + limited + "/repositories")
                .then().statusCode(429).body("code", is("PROVIDER_RATE_LIMITED"))
                .header("Retry-After", notNullValue());
        int seconds = Integer.parseInt(given().when().get("/api/v1/installations/" + limited + "/repositories")
                .then().statusCode(429).extract().header("Retry-After"));
        assertTrue(seconds > 60 && seconds <= 120, "the wait follows GitHub's reset: " + seconds);
        given().when().get("/api/v1/installations/" + down + "/repositories")
                .then().statusCode(503).body("code", is("PROVIDER_UNAVAILABLE")).header("Retry-After", is("30"));
        link(PROJECT, down, R2, false).statusCode(503).body("code", is("PROVIDER_UNAVAILABLE"));
    }

    @Test
    @Order(8)
    @TestSecurity(user = "l-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void aRevokedTokenIsReplacedOnce() {
        FakeGitHub.REVOKE_NEXT.add(GH_INSTALLATION);
        given().when().get("/api/v1/installations/" + installation + "/repositories").then().statusCode(200);
        assertEquals(2, FakeGitHub.MINTED.get(GH_INSTALLATION).get());
    }

    @Test
    @Order(9)
    @TestSecurity(user = "l-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void unlinkingThenLinkingElsewhereReusesTheRow() {
        given().when().delete("/api/v1/projects/" + PROJECT + "/repositories/" + r1).then().statusCode(204);
        assertEquals(1L, TestSupport.unlinked(em, r1, "MANUAL"));
        given().when().get("/api/v1/projects/" + PROJECT + "/repositories")
                .then().statusCode(200).body("items.id", not(hasItem(r1.toString())));
        given().when().delete("/api/v1/projects/" + PROJECT + "/repositories/" + r1)
                .then().statusCode(404).body("code", is("LINKED_REPOSITORY_NOT_FOUND"));
        link(SECOND_PROJECT, installation, R1, false).statusCode(201).body("id", is(r1.toString()))
                .body("projectId", is(SECOND_PROJECT.toString()));
        assertEquals(2L, TestSupport.outboxCount(em, LINKED, r1));
        given().when().delete("/api/v1/projects/" + PROJECT + "/repositories/" + r1)
                .then().statusCode(404).body("code", is("LINKED_REPOSITORY_NOT_FOUND"));
    }

    @Test
    @Order(10)
    @TestSecurity(user = "l-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void accessRemovedOnGitHubIsAnnouncedOnce() {
        r2 = UUID.fromString(link(PROJECT, installation, R2, false).statusCode(201).extract().path("id"));
        TestSupport.webhook("installation_repositories", UUID.randomUUID().toString(), """
                {"action":"removed","installation":{"id":%d,"account":{"login":"acme","type":"Organization"}},
                 "repositories_removed":[{"id":%d,"full_name":"acme/two"}],"repositories_added":[]}"""
                .formatted(GH_INSTALLATION, R2)).statusCode(202);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(1L,
                TestSupport.unlinked(em, r2, "ACCESS_LOST")));
        given().when().get("/api/v1/projects/" + PROJECT + "/repositories")
                .then().statusCode(200).body("items.find { it.id == '%s' }.status".formatted(r2), is("ACCESS_LOST"));
        given().when().delete("/api/v1/projects/" + PROJECT + "/repositories/" + r2).then().statusCode(204);
        assertEquals(0L, TestSupport.unlinked(em, r2, "MANUAL"), "already announced when access was lost");
        assertEquals(1L, TestSupport.unlinked(em, r1, "MANUAL"), "r1 is linked to the second project");
    }

    @Test
    @Order(11)
    @TestSecurity(user = "l-owner", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void repositoriesOfLongClosedProjectsAreUnlinked() {
        UUID r3 = UUID.fromString(link(CLOSED_PROJECT, installation, R3, false).statusCode(201).extract().path("id"));
        UUID r4 = UUID.fromString(link(RECENTLY_CLOSED, installation, R4, false).statusCode(201).extract().path("id"));
        send(TestSupport.stateChanged(CLOSED_PROJECT, ORG, "COMPLETED", OffsetDateTime.now().minusDays(31)));
        send(TestSupport.stateChanged(RECENTLY_CLOSED, ORG, "ABANDONED", OffsetDateTime.now().minusDays(1)));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals(2L, ((Number) TestSupport.scalar(em,
                "select count(*) from repo.project_ref where project_id in (?1, ?2)", CLOSED_PROJECT,
                RECENTLY_CLOSED)).longValue()));
        assertTrue(linking.unlinkClosedProjects() >= 1);
        assertEquals("UNLINKED", status(r3));
        assertEquals(1L, TestSupport.unlinked(em, r3, "PROJECT_CLOSED"));
        assertEquals("LINKED", status(r4));
    }

    @Test
    @Order(12)
    void removingTheAppLosesAccessToEveryLinkedRepository() {
        UUID r4 = UUID.fromString((String) TestSupport.scalar(em,
                "select cast(id as text) from repo.linked_repository where external_repo_id = ?1", R4));
        TestSupport.webhook("installation", UUID.randomUUID().toString(),
                TestSupport.installation("deleted", GH_INSTALLATION, "acme", 1)).statusCode(202);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals("ACCESS_LOST", status(r4)));
        assertEquals("ACCESS_LOST", status(r1));
        assertEquals(1L, TestSupport.unlinked(em, r4, "ACCESS_LOST"));
    }

    @Test
    @Order(13)
    void signingInIsRequired() {
        given().when().get("/api/v1/projects/" + PROJECT + "/repositories").then().statusCode(401);
        link(PROJECT, installation, R1, false).statusCode(401);
        given().when().get("/api/v1/installations/" + installation + "/repositories").then().statusCode(401);
    }

    private ValidatableResponse link(UUID project, UUID installationId, long repository, boolean publicEvidence) {
        return given().contentType("application/json").body(Map.of("installationId", installationId.toString(),
                        "externalRepoId", repository, "publicEvidence", publicEvidence))
                .when().post("/api/v1/projects/" + project + "/repositories").then();
    }

    private void send(String event) {
        connector.source(RepoEventConsumer.PROJECT).send(event);
    }

    private String status(UUID repository) {
        return (String) TestSupport.scalar(em, "select status from repo.linked_repository where id = ?1", repository);
    }
}
