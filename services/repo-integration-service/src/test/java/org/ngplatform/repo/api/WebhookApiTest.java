package org.ngplatform.repo.api;

import io.quarkus.hibernate.orm.PersistenceUnit;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@QuarkusTest
class WebhookApiTest {

    static final String CHANGED = "platform.repo.installation-changed.v1";

    @PersistenceUnit("repo")
    EntityManager em;

    @Test
    void aSignedDeliveryIsAcceptedAndApplied() {
        long id = TestSupport.githubId();
        String delivery = UUID.randomUUID().toString();
        TestSupport.webhook("installation", delivery, TestSupport.installation("created", id, "acme", 501))
                .statusCode(202);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertEquals("PROCESSED", outcome(delivery)));
        assertEquals("ACTIVE", installationColumn(id, "status"));
        assertEquals(501L, ((Number) installationColumn(id, "installed_by_account_id")).longValue());
        assertNull(installationColumn(id, "organisation_id"));
        assertEquals(1L, TestSupport.outboxCount(em, CHANGED, installationId(id)));
    }

    @Test
    void aGitHubRetryIsStoredAndAppliedOnce() {
        long id = TestSupport.githubId();
        String delivery = UUID.randomUUID().toString();
        String body = TestSupport.installation("created", id, "retried", 501);
        TestSupport.webhook("installation", delivery, body).statusCode(202);
        TestSupport.webhook("installation", delivery, body).statusCode(202);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals("PROCESSED", outcome(delivery)));
        assertEquals(1L, ((Number) TestSupport.scalar(em,
                "select count(*) from repo.webhook_delivery where delivery_id = ?1", delivery)).longValue());
        assertEquals(1L, TestSupport.outboxCount(em, CHANGED, installationId(id)));
    }

    @Test
    void suspendUnsuspendAndRemoveFollowGitHub() {
        long id = TestSupport.githubId();
        apply("created", id, "acme-life");
        apply("suspend", id, "acme-life");
        assertEquals("SUSPENDED", installationColumn(id, "status"));
        apply("unsuspend", id, "acme-life");
        assertEquals("ACTIVE", installationColumn(id, "status"));
        apply("deleted", id, "acme-life");
        assertEquals("REMOVED", installationColumn(id, "status"));
        assertEquals(4L, TestSupport.outboxCount(em, CHANGED, installationId(id)));
    }

    @Test
    void anActionThatChangesNothingPublishesNothing() {
        long id = TestSupport.githubId();
        apply("created", id, "acme-same");
        String delivery = apply("new_permissions_accepted", id, "acme-same");
        assertEquals("IGNORED", outcome(delivery));
        apply("unsuspend", id, "acme-same");
        assertEquals(1L, TestSupport.outboxCount(em, CHANGED, installationId(id)));
    }

    @Test
    void anInstallationFirstSeenLaterHasNoInstaller() {
        // the created delivery was missed: nobody may claim it, because the sender of a suspend is not the installer
        long id = TestSupport.githubId();
        apply("suspend", id, "acme-late");
        assertEquals("SUSPENDED", installationColumn(id, "status"));
        assertNull(installationColumn(id, "installed_by_account_id"));
    }

    @Test
    void otherEventsAreStoredAndIgnored() {
        String delivery = UUID.randomUUID().toString();
        TestSupport.webhook("ping", delivery, "{\"zen\":\"Keep it logically awesome.\"}").statusCode(202);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals("IGNORED", outcome(delivery)));
    }

    @Test
    void aBrokenDeliveryIsRetriedThenMarkedFailed() {
        String delivery = UUID.randomUUID().toString();
        TestSupport.webhook("installation", delivery, "{\"action\":\"created\"}").statusCode(202);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals("FAILED", outcome(delivery)));
        assertEquals(2, ((Number) TestSupport.scalar(em,
                "select attempts from repo.webhook_delivery where delivery_id = ?1", delivery)).intValue());
        assertEquals("IllegalArgumentException: The payload has no installation", TestSupport.scalar(em,
                "select last_error from repo.webhook_delivery where delivery_id = ?1", delivery));
    }

    @Test
    void aWrongSignatureIsRefusedAndNotStored() {
        String delivery = UUID.randomUUID().toString();
        given().contentType("application/json").body("{\"action\":\"created\"}")
                .header("X-GitHub-Event", "installation").header("X-GitHub-Delivery", delivery)
                .header("X-Hub-Signature-256", "sha256=" + "0".repeat(64))
                .when().post("/webhooks/github")
                .then().statusCode(401).body("code", is("WEBHOOK_SIGNATURE_INVALID"));
        assertNull(TestSupport.scalar(em, "select event from repo.webhook_delivery where delivery_id = ?1", delivery));
    }

    @Test
    void aBodyChangedAfterSigningIsRefused() {
        byte[] signed = "{\"action\":\"created\"}".getBytes(StandardCharsets.UTF_8);
        given().contentType("application/json").body("{\"action\":\"deleted\"}")
                .header("X-GitHub-Event", "installation").header("X-GitHub-Delivery", UUID.randomUUID().toString())
                .header("X-Hub-Signature-256", org.ngplatform.repo.domain.WebhookSignature.sign(TestSupport.SECRET,
                        signed))
                .when().post("/webhooks/github")
                .then().statusCode(401).body("code", is("WEBHOOK_SIGNATURE_INVALID"));
    }

    @Test
    void aMissingSignatureIsAValidationError() {
        given().contentType("application/json").body("{}")
                .header("X-GitHub-Event", "ping").header("X-GitHub-Delivery", UUID.randomUUID().toString())
                .when().post("/webhooks/github")
                .then().statusCode(400).body("code", is("VALIDATION_FAILED"));
    }

    @Test
    void aSuspendedInstallationLosesItsRepositories() {
        long id = TestSupport.githubId();
        UUID installation = TestSupport.installation(em, id, UUID.randomUUID(), null);
        UUID repository = UUID.randomUUID();
        TestSupport.sql(em, "insert into repo.linked_repository (id, installation_id, project_id, external_repo_id, "
                + "full_name, private, public_evidence, status, created_at, updated_at) values (?1, ?2, ?3, ?4, "
                + "'acme/s', false, false, 'LINKED', now(), now())", repository, installation, UUID.randomUUID(),
                TestSupport.githubId());
        apply("suspend", id, "acme");
        // decided 2026-12-29: suspension loses access as removal does; owners link again after an unsuspend
        assertEquals("ACCESS_LOST", TestSupport.scalar(em, "select status from repo.linked_repository where id = ?1",
                repository));
        assertEquals(1, TestSupport.unlinked(em, repository, "ACCESS_LOST"));
        apply("unsuspend", id, "acme");
        assertEquals("ACCESS_LOST", TestSupport.scalar(em, "select status from repo.linked_repository where id = ?1",
                repository));
    }

    private String apply(String action, long id, String login) {
        String delivery = UUID.randomUUID().toString();
        TestSupport.webhook("installation", delivery, TestSupport.installation(action, id, login, 777))
                .statusCode(202);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertEquals(true, outcome(delivery) != null));
        return delivery;
    }

    private String outcome(String delivery) {
        return (String) TestSupport.scalar(em,
                "select outcome from repo.webhook_delivery where delivery_id = ?1", delivery);
    }

    private Object installationColumn(long externalId, String column) {
        return TestSupport.scalar(em, "select " + column + " from repo.installation "
                + "where external_installation_id = ?1", externalId);
    }

    private UUID installationId(long externalId) {
        return (UUID) installationColumn(externalId, "id");
    }
}
