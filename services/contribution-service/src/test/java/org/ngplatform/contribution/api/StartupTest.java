package org.ngplatform.contribution.api;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

/**
 * The service starts with its database, migrations, outbox relay and caches, and reports ready.
 * Endpoint tests go next to this one: one class per resource, identities from @TestSecurity.
 */
@QuarkusTest
class StartupTest {

    @Test
    void reportsReady() {
        given().when().get("/q/health/ready").then().statusCode(200).body("status", is("UP"));
    }
}
