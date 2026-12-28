package org.ngplatform.repo.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.hibernate.orm.PersistenceUnit;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.common.WithTestResource;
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
import org.ngplatform.repo.infrastructure.messaging.RepoEventConsumer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Evidence fetching (LLD 23.5): contribution events, the internal endpoint and webhooks, against FakeGitHub.
 * Facts are read from the outbox, as contribution-service would receive them.
 */
@QuarkusTest
@WithTestResource(FakeGitHub.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class EvidenceApiTest {

    static final String FETCHED = "platform.repo.evidence-fetched.v1";
    static final String BASE = "0123456789abcdef0123456789abcdef01234567";
    static final String HEAD = "fedcba9876543210fedcba9876543210fedcba98";
    static final String SHA = "1111111111111111111111111111111111111111";
    static final long AUTHOR = TestSupport.githubId();
    static final long OTHER = TestSupport.githubId();
    static final long GH_INSTALLATION = TestSupport.githubId();
    static final long GH_LIMITED = TestSupport.githubId();
    static final long GH_DOWN = TestSupport.githubId();
    static final long REPO = TestSupport.githubId();
    static final long LOST_REPO = TestSupport.githubId();
    static final long OTHER_PROJECTS_REPO = TestSupport.githubId();
    static final long LIMITED_REPO = TestSupport.githubId();
    static final long DOWN_REPO = TestSupport.githubId();
    static final long VANISHED_REPO = TestSupport.githubId();
    static final UUID ORG = UUID.randomUUID();
    static final UUID PROJECT = UUID.randomUUID();
    static final UUID OTHER_PROJECT = UUID.randomUUID();
    static final UUID CONTRIBUTION = UUID.randomUUID();

    static UUID repo;
    static UUID lostRepo;
    static UUID otherProjectsRepo;
    static UUID limitedRepo;
    static UUID downRepo;
    static UUID vanishedRepo;

    @PersistenceUnit("repo")
    EntityManager em;

    @Inject
    @Any
    InMemoryConnector connector;

    @Inject
    ObjectMapper mapper;

    @Test
    @Order(1)
    void repositoriesOnGitHub() {
        FakeGitHub.REPOSITORIES.put(GH_INSTALLATION, List.of(FakeGitHub.repository(REPO, "acme/evidence", true),
                FakeGitHub.repository(OTHER_PROJECTS_REPO, "acme/other", false)));
        FakeGitHub.REPOSITORIES.put(GH_LIMITED, List.of(FakeGitHub.repository(LIMITED_REPO, "acme/l", false)));
        FakeGitHub.REPOSITORIES.put(GH_DOWN, List.of(FakeGitHub.repository(DOWN_REPO, "acme/d", false)));
        FakeGitHub.LIMITED.add(GH_LIMITED);
        FakeGitHub.DOWN.add(GH_DOWN);
        FakeGitHub.ITEMS.put(REPO + "/pulls/42", FakeGitHub.pullRequest(REPO, 42, AUTHOR, "closed", true));
        FakeGitHub.ITEMS.put(REPO + "/pulls/42/reviews/900", FakeGitHub.review(REPO, 42, 900, AUTHOR, "APPROVED"));
        FakeGitHub.ITEMS.put(REPO + "/compare/" + BASE + "..." + HEAD, FakeGitHub.compare(REPO, BASE, HEAD, AUTHOR,
                AUTHOR));
        FakeGitHub.ITEMS.put(REPO + "/compare/" + HEAD + "..." + BASE, FakeGitHub.compare(REPO, HEAD, BASE, AUTHOR,
                OTHER));
        FakeGitHub.ITEMS.put(REPO + "/issues/7", FakeGitHub.issue(REPO, 7, AUTHOR, "open", false));
        FakeGitHub.ITEMS.put(REPO + "/issues/42", FakeGitHub.issue(REPO, 42, AUTHOR, "closed", true));

        UUID installation = TestSupport.installation(em, GH_INSTALLATION, ORG, null);
        repo = linked(installation, PROJECT, REPO, "acme/evidence", "LINKED");
        lostRepo = linked(installation, PROJECT, LOST_REPO, "acme/lost", "ACCESS_LOST");
        otherProjectsRepo = linked(installation, OTHER_PROJECT, OTHER_PROJECTS_REPO, "acme/other", "LINKED");
        limitedRepo = linked(TestSupport.installation(em, GH_LIMITED, ORG, null), PROJECT, LIMITED_REPO, "acme/l",
                "LINKED");
        // linked, but GitHub no longer shows it to the installation
        vanishedRepo = linked(installation, PROJECT, VANISHED_REPO, "acme/vanished", "LINKED");
        downRepo = linked(TestSupport.installation(em, GH_DOWN, ORG, null), PROJECT, DOWN_REPO, "acme/d", "LINKED");
    }

    @Test
    @Order(2)
    void aSubmittedContributionsRepositoryItemsAreRead() {
        UUID pr = UUID.randomUUID();
        UUID review = UUID.randomUUID();
        UUID range = UUID.randomUUID();
        UUID issue = UUID.randomUUID();
        String submitted = submitted(CONTRIBUTION, PROJECT, """
                [{"evidenceId":"%s","kind":"PULL_REQUEST","externalRef":"#42","repositoryId":"%s"},
                 {"evidenceId":"%s","kind":"REVIEW","externalRef":"42/900","repositoryId":"%s"},
                 {"evidenceId":"%s","kind":"COMMIT_RANGE","externalRef":"%s...%s","repositoryId":"%s"},
                 {"evidenceId":"%s","kind":"ISSUE","externalRef":"7","repositoryId":"%s"},
                 {"evidenceId":"%s","kind":"LINK"}]"""
                .formatted(pr, repo, review, repo, range, BASE, HEAD, repo, issue, repo, UUID.randomUUID()));
        send(submitted);
        send(submitted);

        JsonNode f = fact(pr);
        assertEquals(CONTRIBUTION.toString(), f.path("contributionId").asText());
        assertEquals(repo.toString(), f.path("linkedRepositoryId").asText());
        assertEquals(PROJECT.toString(), f.path("projectId").asText());
        assertEquals("PULL_REQUEST", f.path("kind").asText());
        assertEquals("42", f.path("externalId").asText(), "the contract form, not the submitted '#42'");
        assertEquals("MERGED", f.path("state").asText());
        assertEquals(AUTHOR, f.path("authorAccountId").asLong());
        assertEquals("dev", f.path("authorLogin").asText());
        assertTrue(f.path("url").asText().endsWith("/pull/42"));
        assertNotNull(f.path("fetchedAt").textValue());

        assertEquals("APPROVED", fact(review).path("state").asText());
        assertEquals(AUTHOR, fact(review).path("authorAccountId").asLong());
        JsonNode r = fact(range);
        assertEquals("COMMIT_RANGE", r.path("kind").asText());
        assertEquals("COMMITTED", r.path("state").asText());
        assertEquals(AUTHOR, r.path("authorAccountId").asLong());
        assertEquals("OPEN", fact(issue).path("state").asText());

        // the replayed event asked for nothing new; nothing is read or published twice
        assertEquals(1, facts(pr).size());
        assertEquals(1, FakeGitHub.ITEM_READS.get(REPO + "/pulls/42").get());
        // a private repository's titles and texts are never kept or published
        String all = String.join("", TestSupport.scalar(em, "select string_agg(envelope, '') from repo.outbox "
                + "where type = ?1", FETCHED).toString());
        assertFalse(all.contains("secret"));
        assertEquals(4L, ((Number) TestSupport.scalar(em, "select count(*) from repo.evidence_record "
                + "where linked_repository_id = ?1", repo)).longValue());
    }

    @Test
    @Order(3)
    void itemsThatCannotBeReadAreUnavailableWithTheReason() {
        UUID malformed = UUID.randomUUID();
        UUID missing = UUID.randomUUID();
        UUID pullRequestAsIssue = UUID.randomUUID();
        UUID mixedRange = UUID.randomUUID();
        UUID unknownRepository = UUID.randomUUID();
        UUID otherProject = UUID.randomUUID();
        UUID lost = UUID.randomUUID();
        UUID noRef = UUID.randomUUID();
        send(evidenceAdded(CONTRIBUTION, PROJECT, """
                [{"evidenceId":"%s","kind":"PULL_REQUEST","externalRef":"https://github.com/acme/x/pull/1","repositoryId":"%s"},
                 {"evidenceId":"%s","kind":"PULL_REQUEST","externalRef":"404","repositoryId":"%s"},
                 {"evidenceId":"%s","kind":"ISSUE","externalRef":"42","repositoryId":"%s"},
                 {"evidenceId":"%s","kind":"COMMIT_RANGE","externalRef":"%s...%s","repositoryId":"%s"},
                 {"evidenceId":"%s","kind":"PULL_REQUEST","externalRef":"1","repositoryId":"%s"},
                 {"evidenceId":"%s","kind":"PULL_REQUEST","externalRef":"1","repositoryId":"%s"},
                 {"evidenceId":"%s","kind":"PULL_REQUEST","externalRef":"1","repositoryId":"%s"},
                 {"evidenceId":"%s","kind":"ISSUE","repositoryId":"%s"}]"""
                .formatted(malformed, repo, missing, repo, pullRequestAsIssue, repo, mixedRange, HEAD, BASE, repo,
                        unknownRepository, UUID.randomUUID(), otherProject, otherProjectsRepo, lost, lostRepo,
                        noRef, repo)));

        unavailable(malformed, "INVALID_REFERENCE");
        assertEquals("https://github.com/acme/x/pull/1", fact(malformed).path("externalId").asText());
        assertEquals("https://github.com/acme/evidence", fact(malformed).path("url").asText());
        unavailable(missing, "NOT_FOUND");
        unavailable(pullRequestAsIssue, "NOT_FOUND");
        unavailable(unknownRepository, "NOT_LINKED");
        assertTrue(fact(unknownRepository).path("url").isMissingNode());
        assertEquals(PROJECT.toString(), fact(unknownRepository).path("projectId").asText());
        unavailable(otherProject, "NOT_LINKED");
        unavailable(lost, "ACCESS_LOST");
        unavailable(noRef, "INVALID_REFERENCE");

        // commits by different authors: the range is read, but no author is named
        JsonNode mixed = fact(mixedRange);
        assertEquals("COMMITTED", mixed.path("state").asText());
        assertTrue(mixed.path("authorAccountId").isMissingNode());
        assertTrue(mixed.path("authorLogin").isMissingNode());
    }

    @Test
    @Order(4)
    @TestSecurity(user = "contribution-service", roles = "service")
    void contributionServiceAsksAgainThroughTheEndpoint() {
        UUID item = UUID.randomUUID();
        FakeGitHub.ITEMS.put(REPO + "/pulls/43", FakeGitHub.pullRequest(REPO, 43, AUTHOR, "open", false));
        given().contentType("application/json").body("""
                        {"contributionId":"%s","projectId":"%s","items":[{"evidenceId":"%s","kind":"PULL_REQUEST",
                         "externalRef":"43","repositoryId":"%s"}]}""".formatted(CONTRIBUTION, PROJECT, item, repo))
                .when().post("/internal/v1/evidence/fetch").then().statusCode(202);
        JsonNode f = fact(item);
        assertEquals("OPEN", f.path("state").asText());
        assertEquals(PROJECT.toString(), f.path("projectId").asText());

        // the same item asked for again is read again and answered again
        FakeGitHub.ITEMS.put(REPO + "/pulls/43", FakeGitHub.pullRequest(REPO, 43, AUTHOR, "closed", true));
        given().contentType("application/json").body("""
                        {"contributionId":"%s","items":[{"evidenceId":"%s","kind":"PULL_REQUEST","externalRef":"43",
                         "repositoryId":"%s"}]}""".formatted(CONTRIBUTION, item, repo))
                .when().post("/internal/v1/evidence/fetch").then().statusCode(202);
        await().atMost(Duration.ofSeconds(10)).until(() -> facts(item).size() == 2);
        assertEquals("MERGED", facts(item).get(1).path("state").asText());
    }

    @Test
    @Order(4)
    @TestSecurity(user = "contribution-service", roles = "service")
    void theNamedProjectDecidesWhichRepositoriesCount() {
        UUID other = UUID.randomUUID();
        UUID older = UUID.randomUUID();
        // the request names another project than the one the repository is linked to
        given().contentType("application/json").body("""
                        {"contributionId":"%s","projectId":"%s","items":[{"evidenceId":"%s","kind":"PULL_REQUEST",
                         "externalRef":"42","repositoryId":"%s"}]}"""
                        .formatted(UUID.randomUUID(), OTHER_PROJECT, other, repo))
                .when().post("/internal/v1/evidence/fetch").then().statusCode(202);
        unavailable(other, "NOT_LINKED");
        assertEquals(OTHER_PROJECT.toString(), fact(other).path("projectId").asText());
        // an older caller without projectId: the project of the contribution's earlier events
        given().contentType("application/json").body("""
                        {"contributionId":"%s","items":[{"evidenceId":"%s","kind":"PULL_REQUEST","externalRef":"42",
                         "repositoryId":"%s"}]}""".formatted(CONTRIBUTION, older, repo))
                .when().post("/internal/v1/evidence/fetch").then().statusCode(202);
        assertEquals("MERGED", fact(older).path("state").asText());
        assertEquals(PROJECT.toString(), fact(older).path("projectId").asText());
    }

    @Test
    @Order(4)
    void aRepositoryGitHubNoLongerShowsLosesItsLink() {
        UUID item = UUID.randomUUID();
        send(evidenceAdded(CONTRIBUTION, PROJECT, """
                [{"evidenceId":"%s","kind":"PULL_REQUEST","externalRef":"1","repositoryId":"%s"}]"""
                .formatted(item, vanishedRepo)));
        unavailable(item, "ACCESS_LOST");
        assertEquals("https://github.com/acme/vanished", fact(item).path("url").asText());
        assertEquals("ACCESS_LOST", TestSupport.scalar(em, "select status from repo.linked_repository where id = ?1",
                vanishedRepo));
        assertEquals(1, TestSupport.unlinked(em, vanishedRepo, "ACCESS_LOST"));
    }

    @Test
    @Order(4)
    @TestSecurity(user = "someone", roles = "contributor")
    void onlyServicesMayAsk() {
        given().contentType("application/json").body("""
                        {"contributionId":"%s","items":[]}""".formatted(CONTRIBUTION))
                .when().post("/internal/v1/evidence/fetch").then().statusCode(403);
    }

    @Test
    @Order(5)
    void aMergedPullRequestIsReadAgainAndAnnouncedOnlyWhenItChanged() {
        FakeGitHub.ITEMS.put(REPO + "/pulls/50", FakeGitHub.pullRequest(REPO, 50, AUTHOR, "closed", true));
        String merged = pullRequestWebhook(50, "closed", true);
        TestSupport.webhook("pull_request", UUID.randomUUID().toString(), merged).statusCode(202);
        await().atMost(Duration.ofSeconds(10)).until(() -> webhookFacts("50").size() == 1);
        JsonNode f = webhookFacts("50").get(0);
        assertEquals("MERGED", f.path("state").asText());
        assertEquals(PROJECT.toString(), f.path("projectId").asText());
        assertTrue(f.path("contributionId").isMissingNode());
        assertTrue(f.path("evidenceId").isMissingNode());

        // GitHub delivers again: the item is read again, but nothing changed, so nothing is announced
        TestSupport.webhook("pull_request", UUID.randomUUID().toString(), merged).statusCode(202);
        await().atMost(Duration.ofSeconds(10)).until(() -> FakeGitHub.ITEM_READS.get(REPO + "/pulls/50").get() == 2
                && pending() == 0);
        assertEquals(1, webhookFacts("50").size());

        // pull requests closed without merging, and opened ones, are not evidence
        int reads = FakeGitHub.ITEM_READS.get(REPO + "/pulls/50").get();
        TestSupport.webhook("pull_request", UUID.randomUUID().toString(), pullRequestWebhook(50, "closed", false));
        TestSupport.webhook("pull_request", UUID.randomUUID().toString(), pullRequestWebhook(50, "opened", false));
        await().atMost(Duration.ofSeconds(10)).until(() -> unprocessedDeliveries() == 0);
        assertEquals(reads, FakeGitHub.ITEM_READS.get(REPO + "/pulls/50").get());
    }

    @Test
    @Order(6)
    void submittedReviewsAreReadAndPushesAreNot() {
        FakeGitHub.ITEMS.put(REPO + "/pulls/50/reviews/901", FakeGitHub.review(REPO, 50, 901, OTHER, "COMMENTED"));
        FakeGitHub.ITEMS.put(REPO + "/commits/" + SHA, FakeGitHub.commit(REPO, SHA, AUTHOR));
        TestSupport.webhook("pull_request_review", UUID.randomUUID().toString(), """
                {"action":"submitted","installation":{"id":%d},"repository":{"id":%d,"default_branch":"main"},
                 "pull_request":{"number":50},"review":{"id":901}}""".formatted(GH_INSTALLATION, REPO));
        String push = UUID.randomUUID().toString();
        TestSupport.webhook("push", push, push("refs/heads/main", SHA));

        await().atMost(Duration.ofSeconds(10)).until(() -> webhookFacts("50/901").size() == 1);
        // any review counts, whatever its state (decided 2026-12-28); its state is reported as it is
        assertEquals(OTHER, webhookFacts("50/901").get(0).path("authorAccountId").asLong());
        assertEquals("OPEN", webhookFacts("50/901").get(0).path("state").asText());
        // pushes are not read at launch (decided 2026-12-28)
        await().atMost(Duration.ofSeconds(10)).until(() -> "IGNORED".equals(TestSupport.scalar(em,
                "select outcome from repo.webhook_delivery where delivery_id = ?1", push)));
        assertEquals(null, FakeGitHub.ITEM_READS.get(REPO + "/commits/" + SHA));
        assertTrue(webhookFacts(SHA).isEmpty());
    }

    @Test
    @Order(6)
    void webhooksForRepositoriesThatAreNotLinkedAreIgnored() {
        String delivery = UUID.randomUUID().toString();
        TestSupport.webhook("pull_request", delivery, """
                {"action":"closed","installation":{"id":%d},"repository":{"id":%d},
                 "pull_request":{"number":1,"merged":true}}""".formatted(GH_INSTALLATION, TestSupport.githubId()))
                .statusCode(202);
        await().atMost(Duration.ofSeconds(10)).until(() -> "IGNORED".equals(TestSupport.scalar(em,
                "select outcome from repo.webhook_delivery where delivery_id = ?1", delivery)));
    }

    @Test
    @Order(7)
    void rateLimitsWaitWithoutCountingAndOutagesAreGivenUpAndSaidSo() {
        UUID limited = UUID.randomUUID();
        UUID down = UUID.randomUUID();
        send(evidenceAdded(CONTRIBUTION, PROJECT, """
                [{"evidenceId":"%s","kind":"PULL_REQUEST","externalRef":"1","repositoryId":"%s"},
                 {"evidenceId":"%s","kind":"PULL_REQUEST","externalRef":"1","repositoryId":"%s"}]"""
                .formatted(limited, limitedRepo, down, downRepo)));

        await().atMost(Duration.ofSeconds(10)).until(() -> "FAILED".equals(fetchStatus(down)));
        assertEquals(2, ((Number) TestSupport.scalar(em, "select attempts from repo.evidence_fetch "
                + "where evidence_id = ?1", down)).intValue());
        await().atMost(Duration.ofSeconds(10)).until(() -> TestSupport.scalar(em, "select last_error from "
                + "repo.evidence_fetch where evidence_id = ?1", limited) != null);
        assertEquals("PENDING", fetchStatus(limited));
        assertEquals(0, ((Number) TestSupport.scalar(em, "select attempts from repo.evidence_fetch "
                + "where evidence_id = ?1", limited)).intValue());
        assertTrue((Boolean) TestSupport.scalar(em, "select next_attempt_at > now() + interval '1 minute' from "
                + "repo.evidence_fetch where evidence_id = ?1", limited), "waits for GitHub's reset");
        assertTrue(facts(limited).isEmpty());
        // given up: the contributor sees why (decided 2026-12-28)
        unavailable(down, "PROVIDER_UNAVAILABLE");
        assertEquals("https://github.com/acme/d", fact(down).path("url").asText());
        assertEquals(1, facts(down).size());
    }

    // ---- helpers

    private UUID linked(UUID installation, UUID project, long externalRepoId, String fullName, String status) {
        UUID id = UUID.randomUUID();
        TestSupport.sql(em, "insert into repo.linked_repository (id, installation_id, project_id, external_repo_id, "
                + "full_name, default_branch, private, public_evidence, status, created_at, updated_at) values "
                + "(?1, ?2, ?3, ?4, ?5, 'main', true, false, ?6, now(), now())", id, installation, project,
                externalRepoId, fullName, status);
        return id;
    }

    private void send(String event) {
        connector.source(RepoEventConsumer.CONTRIBUTION).send(event);
    }

    private static String submitted(UUID contribution, UUID project, String evidence) {
        return TestSupport.event(UUID.randomUUID().toString(), "contribution-service",
                "platform.contribution.submitted.v1", OffsetDateTime.now(), """
                        {"contributionId":"%s","contributorId":"%s","projectId":"%s","type":"CODE",
                         "versionNumber":1,"skillIds":[],"evidence":%s}"""
                        .formatted(contribution, UUID.randomUUID(), project, evidence));
    }

    private static String evidenceAdded(UUID contribution, UUID project, String evidence) {
        return TestSupport.event(UUID.randomUUID().toString(), "contribution-service",
                "platform.contribution.evidence-added.v1", OffsetDateTime.now(), """
                        {"contributionId":"%s","contributorId":"%s","projectId":"%s","versionNumber":1,
                         "evidence":%s}""".formatted(contribution, UUID.randomUUID(), project, evidence));
    }

    private static String pullRequestWebhook(int number, String action, boolean merged) {
        return """
                {"action":"%s","installation":{"id":%d},"repository":{"id":%d,"default_branch":"main"},
                 "pull_request":{"number":%d,"merged":%s}}""".formatted(action, GH_INSTALLATION, REPO, number, merged);
    }

    private static String push(String ref, String sha) {
        return """
                {"ref":"%s","deleted":false,"installation":{"id":%d},"repository":{"id":%d,"default_branch":"main"},
                 "commits":[{"id":"%s"},{"id":"%s"}]}""".formatted(ref, GH_INSTALLATION, REPO, sha, sha);
    }

    /** The one fact for the evidence item, waiting until it is there. */
    private JsonNode fact(UUID evidenceId) {
        await().atMost(Duration.ofSeconds(10)).until(() -> !facts(evidenceId).isEmpty());
        List<JsonNode> all = facts(evidenceId);
        return all.get(all.size() - 1);
    }

    private void unavailable(UUID evidenceId, String reason) {
        JsonNode f = fact(evidenceId);
        assertEquals("UNAVAILABLE", f.path("state").asText(), f.toString());
        assertEquals(reason, f.path("unavailableReason").asText(), f.toString());
        assertTrue(f.path("authorAccountId").isMissingNode());
    }

    private List<JsonNode> facts(UUID evidenceId) {
        return envelopes("select envelope from repo.outbox where type = ?1 and subject = ?2 order by created_at",
                FETCHED, evidenceId.toString());
    }

    private List<JsonNode> webhookFacts(String externalId) {
        return envelopes("select envelope from repo.outbox where type = ?1 and subject = ?2 order by created_at",
                FETCHED, repo.toString()).stream()
                .filter(f -> externalId.equals(f.path("externalId").asText())).toList();
    }

    @SuppressWarnings("unchecked")
    private List<JsonNode> envelopes(String sql, Object... params) {
        List<Object> rows = QuarkusTransaction.requiringNew().call(() -> {
            var q = em.createNativeQuery(sql);
            for (int i = 0; i < params.length; i++) {
                q.setParameter(i + 1, params[i]);
            }
            return q.getResultList();
        });
        return rows.stream().map(r -> {
            try {
                return mapper.readTree(r.toString()).path("data");
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }).toList();
    }

    private String fetchStatus(UUID evidenceId) {
        return (String) TestSupport.scalar(em, "select status from repo.evidence_fetch where evidence_id = ?1",
                evidenceId);
    }

    private long pending() {
        return ((Number) TestSupport.scalar(em, "select count(*) from repo.evidence_fetch where status = 'PENDING' "
                + "and linked_repository_id = ?1", repo)).longValue();
    }

    private long unprocessedDeliveries() {
        return ((Number) TestSupport.scalar(em, "select count(*) from repo.webhook_delivery where processed_at is null"))
                .longValue();
    }
}
