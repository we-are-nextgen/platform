package org.ngplatform.deploy.reward;

import io.quarkus.arc.All;
import io.quarkus.hibernate.orm.PersistenceUnit;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.smallrye.reactive.messaging.memory.InMemoryConnector;
import jakarta.enterprise.inject.Any;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.security.PlatformIdentityAugmentor;
import org.ngplatform.platform.test.TestPeople;
import org.ngplatform.platform.test.TestPersonContexts;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** reward-app runs reward-service alone: its schema, its channels, its routes and titles (LLD 22, D37). */
@QuarkusTest
class RewardAppTest {

    static {
        TestPersonContexts.put(TestPeople.person().build("reward-app-person"));
    }

    @PersistenceUnit("reward")
    EntityManager reward;

    @Inject
    @Any
    InMemoryConnector connector;

    @Inject
    @All
    List<Outbox> outboxes;

    @Test
    void startsWithRewardServiceOnly() {
        given().when().get("/q/health/ready").then().statusCode(200).body("status", is("UP"));
        assertEquals(List.of("reward"), outboxes.stream().map(Outbox::context).toList());
        given().when().get("/api/v1/me/rewards").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "reward-app-person", roles = "contributor", augmentors = PlatformIdentityAugmentor.class)
    void servesRewardRoutesWithTheirTitles() {
        given().when().get("/api/v1/me/rewards").then().statusCode(200).body("items", hasSize(0));
        given().when().get("/api/v1/rewards/" + UUID.randomUUID()).then().statusCode(404)
                .body("code", is("REWARD_NOT_FOUND")).body("title", is("No reward with this ID for the caller"));
    }

    @Test
    void handlesProjectEventsInItsOwnSchema() {
        UUID offer = UUID.randomUUID();
        connector.source("reward-project-events").send("""
                {"specversion":"1.0","id":"%s","source":"/platform/project-service",
                 "type":"platform.project.reward-offer-added.v1","time":"%s","datacontenttype":"application/json",
                 "data":{"offerId":"%s","projectId":"%s","organisationId":"%s","type":"VOUCHER",
                         "funderOrganisationId":"%s","quantity":3}}
                """.formatted(UUID.randomUUID(), OffsetDateTime.now(), offer, UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID()));
        await().atMost(Duration.ofSeconds(10)).until(() -> QuarkusTransaction.requiringNew().call(() ->
                ((Number) reward.createNativeQuery("select count(*) from reward.reward_offer where id = ?1")
                        .setParameter(1, offer).getSingleResult()).longValue()) == 1);
    }
}
