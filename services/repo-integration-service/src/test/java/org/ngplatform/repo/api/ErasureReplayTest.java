package org.ngplatform.repo.api;

import io.quarkus.hibernate.orm.PersistenceUnit;
import io.quarkus.test.common.WithTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.smallrye.reactive.messaging.memory.InMemoryConnector;
import jakarta.enterprise.inject.Any;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.ngplatform.repo.infrastructure.messaging.RepoEventConsumer;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** PersonErased (LLD 23.5): memberships, signals, evidence authors and installers of the person's accounts go. */
@QuarkusTest
@WithTestResource(FakeGitHub.class)
class ErasureReplayTest {

    static final long ACCOUNT = TestSupport.githubId();
    static final long KEPT = TestSupport.githubId();

    @PersistenceUnit("repo")
    EntityManager em;

    @Inject
    @Any
    InMemoryConnector connector;

    @Test
    @TestSecurity(user = "trust-safety-service", roles = "service")
    void theErasedPersonsGitHubDataIsRemovedAndReplaysChangeNothing() {
        UUID person = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        UUID project = UUID.randomUUID();
        UUID organisation = UUID.randomUUID();
        UUID installation = TestSupport.installation(em, TestSupport.githubId(), organisation, ACCOUNT);
        connector.source(RepoEventConsumer.PROJECT).send(TestSupport.memberAdded(project, organisation, person,
                "OWNER"));
        connector.source(RepoEventConsumer.PROJECT).send(TestSupport.memberAdded(project, organisation, other,
                "MEMBER"));
        UUID repository = UUID.randomUUID();
        TestSupport.sql(em, "insert into repo.linked_repository (id, installation_id, project_id, external_repo_id, "
                + "full_name, private, public_evidence, status, created_at, updated_at) values (?1, ?2, ?3, ?4, "
                + "'acme/e', false, false, 'LINKED', now(), now())", repository, installation, project,
                TestSupport.githubId());
        TestSupport.sql(em, "insert into repo.evidence_record (id, linked_repository_id, kind, external_id, "
                + "author_account_id, author_login, state, url, content_hash, fetched_at) values "
                + "(?1, ?2, 'PULL_REQUEST', '1', ?3, 'erased-login', 'MERGED', 'https://github.com/acme/e/pull/1', "
                + "'h', now()), (?4, ?2, 'PULL_REQUEST', '2', ?5, 'kept-login', 'MERGED', "
                + "'https://github.com/acme/e/pull/2', 'h', now())", UUID.randomUUID(), repository, ACCOUNT,
                UUID.randomUUID(), KEPT);
        FakeGitHub.ACCOUNTS.put(ACCOUNT, FakeGitHub.account(ACCOUNT, "erased-login", 1));
        given().when().get("/internal/v1/accounts/" + ACCOUNT + "/signals").then().statusCode(200);
        await().atMost(Duration.ofSeconds(10)).until(() -> count("select count(*) from repo.project_member "
                + "where project_id = ?1", project) == 2);

        String erased = TestSupport.event(UUID.randomUUID().toString(), "profile-service",
                "platform.profile.person-erased.v1", OffsetDateTime.now(), """
                        {"personId":"%s","erasedAt":"%s","linkedAccountIds":[%d]}"""
                        .formatted(person, OffsetDateTime.now(), ACCOUNT));
        connector.source(RepoEventConsumer.PROFILE).send(erased);
        connector.source(RepoEventConsumer.PROFILE).send(erased);

        await().atMost(Duration.ofSeconds(10)).until(() -> count("select count(*) from repo.account_signals "
                + "where external_account_id = ?1", ACCOUNT) == 0);
        assertEquals(0, count("select count(*) from repo.project_member where person_id = ?1", person));
        assertEquals(1, count("select count(*) from repo.project_member where person_id = ?1", other));
        assertNull(TestSupport.scalar(em, "select author_account_id from repo.evidence_record "
                + "where linked_repository_id = ?1 and external_id = '1'", repository));
        assertNull(TestSupport.scalar(em, "select author_login from repo.evidence_record "
                + "where linked_repository_id = ?1 and external_id = '1'", repository));
        assertEquals("kept-login", TestSupport.scalar(em, "select author_login from repo.evidence_record "
                + "where linked_repository_id = ?1 and external_id = '2'", repository));
        assertNull(TestSupport.scalar(em, "select installed_by_account_id from repo.installation where id = ?1",
                installation));

        // the cached signals went with the erasure: the next request asks GitHub again
        int reads = FakeGitHub.ACCOUNT_READS.get(ACCOUNT).get();
        TestSupport.installation(em, TestSupport.githubId(), organisation, ACCOUNT);
        given().when().get("/internal/v1/accounts/" + ACCOUNT + "/signals").then().statusCode(200)
                .body("login", is("erased-login"));
        assertEquals(reads + 1, FakeGitHub.ACCOUNT_READS.get(ACCOUNT).get());
    }

    private long count(String sql, Object param) {
        return ((Number) TestSupport.scalar(em, sql, param)).longValue();
    }
}
