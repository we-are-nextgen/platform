package org.ngplatform.profile.api;

import io.quarkus.test.common.WithTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

/** GET /internal/v1/people/{personId}/linked-accounts against a stand-in for the Keycloak admin API. */
@QuarkusTest
@WithTestResource(KeycloakAdminStub.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class LinkedAccountsApiTest {

    static String personId;

    static String path(Object id) {
        return "/internal/v1/people/" + id + "/linked-accounts";
    }

    @Test
    @Order(1)
    @TestSecurity(user = "linked-person", roles = "contributor")
    void onlyServicesMayAsk() {
        personId = given().when().get("/api/v1/me").then().statusCode(200).extract().path("id");
        given().when().get(path(personId)).then().statusCode(403);
    }

    @Test
    @Order(2)
    @TestSecurity(user = "contribution-client", roles = "service")
    void repositoryAccountsOnlyWithNumericIds() {
        KeycloakAdminStub.IDENTITIES.put("linked-person", """
                [{"identityProvider":"github","userId":"9007199254740993","userName":"octo"},
                 {"identityProvider":"google","userId":"not-a-number","userName":"octo@example.org"}]""");
        given().when().get(path(personId)).then().statusCode(200)
                .body("personId", is(personId))
                .body("accounts", hasSize(1))
                .body("accounts[0].provider", is("GITHUB"))
                .body("accounts[0].externalAccountId", equalTo(9007199254740993L))
                .body("accounts[0].login", is("octo"));
    }

    @Test
    @Order(3)
    @TestSecurity(user = "contribution-client", roles = "service")
    void anOutageIsNotAnEmptyAnswer() {
        for (int status : new int[]{500, 403, 404}) {
            KeycloakAdminStub.failWith = status;
            try {
                given().when().get(path(personId)).then().statusCode(503)
                        .header("Retry-After", notNullValue()).body("code", is("DEPENDENCY_UNAVAILABLE"));
            } finally {
                KeycloakAdminStub.failWith = 0;
            }
        }
    }

    @Test
    @Order(4)
    @TestSecurity(user = "contribution-client", roles = "service")
    void noKeycloakUserMeansNoAccountsAndNoPersonIsNotFound() {
        KeycloakAdminStub.IDENTITIES.remove("linked-person");
        given().when().get(path(personId)).then().statusCode(200).body("accounts", hasSize(0));
        given().when().get(path(UUID.randomUUID())).then().statusCode(404).body("code", is("PROFILE_NOT_FOUND"));
    }
}
