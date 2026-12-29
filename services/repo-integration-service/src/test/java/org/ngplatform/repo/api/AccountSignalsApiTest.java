package org.ngplatform.repo.api;

import io.quarkus.hibernate.orm.PersistenceUnit;
import io.quarkus.test.common.WithTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** GET /internal/v1/accounts/{id}/signals (LLD 23.5): public signals, cached for a day, for trust-safety-service. */
@QuarkusTest
@WithTestResource(FakeGitHub.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@TestSecurity(user = "trust-safety-service", roles = "service")
class AccountSignalsApiTest {

    static final long ACCOUNT = TestSupport.githubId();
    static final long VANISHING = TestSupport.githubId();
    static final long NEVER = TestSupport.githubId();

    @PersistenceUnit("repo")
    EntityManager em;

    @Test
    @Order(1)
    void anAccountsPublicSignalsAreReadOnceADay() {
        // an installation the account made itself is preferred for reading it
        TestSupport.installation(em, TestSupport.githubId(), UUID.randomUUID(), ACCOUNT);
        FakeGitHub.ACCOUNTS.put(ACCOUNT, FakeGitHub.account(ACCOUNT, "octo", 12));
        given().when().get("/internal/v1/accounts/" + ACCOUNT + "/signals").then().statusCode(200)
                .body("externalAccountId", is(ACCOUNT)).body("login", is("octo"))
                .body("accountCreatedAt", is("2015-03-01T10:00:00Z")).body("suspended", is(false))
                .body("publicRepos", is(12)).body("fetchedAt", notNullValue());
        given().when().get("/internal/v1/accounts/" + ACCOUNT + "/signals").then().statusCode(200)
                .body("login", is("octo"));
        assertEquals(1, FakeGitHub.ACCOUNT_READS.get(ACCOUNT).get(), "the second answer comes from the cache");
        assertEquals("octo", TestSupport.scalar(em,
                "select login from repo.account_signals where external_account_id = ?1", ACCOUNT));
    }

    @Test
    @Order(2)
    void anAccountSeenBeforeThatGitHubNoLongerShowsIsSuspended() {
        TestSupport.installation(em, TestSupport.githubId(), UUID.randomUUID(), VANISHING);
        // seen before (the cache has expired since)
        TestSupport.sql(em, "insert into repo.account_signals values (?1, 'gone-now', null, false, 3, now())",
                VANISHING);
        given().when().get("/internal/v1/accounts/" + VANISHING + "/signals").then().statusCode(200)
                .body("login", is("gone-now")).body("suspended", is(true)).body("publicRepos", is(3));
    }

    @Test
    @Order(3)
    void anAccountNeverSeenAndUnknownToGitHubIsNotFound() {
        TestSupport.installation(em, TestSupport.githubId(), UUID.randomUUID(), NEVER);
        given().when().get("/internal/v1/accounts/" + NEVER + "/signals").then().statusCode(404)
                .body("code", is("NOT_FOUND"));
        // errors are not cached: once GitHub knows the account, it is answered
        FakeGitHub.ACCOUNTS.put(NEVER, FakeGitHub.account(NEVER, "late", 0));
        given().when().get("/internal/v1/accounts/" + NEVER + "/signals").then().statusCode(200)
                .body("login", is("late"));
    }
}
