package org.ngplatform.deploy.core;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.GetResponse;
import io.quarkus.arc.All;
import io.quarkus.hibernate.orm.PersistenceUnit;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;
import org.ngplatform.platform.events.Outbox;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Against a real RabbitMQ: each module publishes to its own exchange, and one event from another service reaches the
 * queues of every module. A message nobody can read ends in the dead letter queue of each.
 */
@QuarkusTest
@TestProfile(CoreAppBrokerTest.RealBroker.class)
class CoreAppBrokerTest {

    public static class RealBroker implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            Map<String, String> config = new HashMap<>();
            config.put("quarkus.rabbitmq.devservices.enabled", "true");
            for (String in : List.of("profile-trust-safety", "project-reward", "project-profile",
                    "project-trust-safety", "project-contribution", "contribution-project", "contribution-repo",
                    "contribution-profile", "contribution-skill", "contribution-trust-safety",
                    "contribution-reward", "repo-project", "repo-profile", "repo-contribution", "skill-contribution",
                    "skill-profile", "skill-lab")) {
                config.put("mp.messaging.incoming." + in + "-events.connector", "smallrye-rabbitmq");
            }
            for (String out : List.of("profile", "project", "contribution", "repo", "skill")) {
                config.put("mp.messaging.outgoing." + out + "-events-out.connector", "smallrye-rabbitmq");
            }
            return config;
        }
    }

    @ConfigProperty(name = "rabbitmq-host")
    String host;
    @ConfigProperty(name = "rabbitmq-port")
    int port;
    @ConfigProperty(name = "rabbitmq-username")
    String username;
    @ConfigProperty(name = "rabbitmq-password")
    String password;

    @Inject
    @All
    List<Outbox> outboxes;

    @PersistenceUnit("profile")
    EntityManager profile;

    @PersistenceUnit("project")
    EntityManager project;

    @PersistenceUnit("contribution")
    EntityManager contribution;

    @Test
    void ownExchangesOutAndOwnQueuesIn() throws Exception {
        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(host);
        factory.setPort(port);
        factory.setUsername(username);
        factory.setPassword(password);
        try (Connection connection = factory.newConnection(); Channel channel = connection.createChannel()) {
            for (Outbox outbox : outboxes) {
                String exchange = "platform." + outbox.context();
                channel.exchangeDeclare(exchange, "topic", true);
                channel.queueDeclare("probe." + outbox.context(), false, false, true, null);
                channel.queueBind("probe." + outbox.context(), exchange, "#");
            }
            for (Outbox outbox : outboxes) {
                QuarkusTransaction.requiringNew().run(() ->
                        outbox.publish("ModuleChecked", null, Map.of("module", outbox.context())));
            }
            for (Outbox outbox : outboxes) {
                String queue = "probe." + outbox.context();
                GetResponse message = await().atMost(Duration.ofSeconds(15))
                        .until(() -> channel.basicGet(queue, true), m -> m != null);
                assertEquals("platform." + outbox.context() + ".module-checked.v1",
                        message.getEnvelope().getRoutingKey());
                assertTrue(new String(message.getBody(), StandardCharsets.UTF_8)
                        .contains("/platform/" + CoreAppTest.service(outbox.context())));
                assertNull(channel.basicGet(queue, true));
            }

            UUID eventId = UUID.randomUUID();
            String type = "platform.trust-safety.sanction-applied.v1";
            channel.basicPublish("platform.trust-safety", type,
                    new AMQP.BasicProperties.Builder().contentType("application/cloudevents+json").build(), """
                            {"specversion":"1.0","id":"%s","source":"/platform/trust-safety-service","type":"%s",
                             "time":"%s","datacontenttype":"application/json",
                             "data":{"sanctionId":"%s","subjectType":"PERSON","subjectId":"%s","type":"WARNING",
                                     "reason":"Check"}}
                            """.formatted(eventId, type, OffsetDateTime.now(), UUID.randomUUID(), UUID.randomUUID())
                            .getBytes(StandardCharsets.UTF_8));
            for (EntityManager em : List.of(profile, project, contribution)) {
                await().atMost(Duration.ofSeconds(15)).until(() -> handled(em, eventId) == 1);
            }

            // repo-integration's and skill's own queues are bound on the real broker
            for (String queue : List.of("repo.project", "repo.profile", "repo.contribution", "skill.contribution",
                    "skill.profile", "skill.lab")) {
                channel.queueDeclarePassive(queue);
            }

            channel.basicPublish("platform.trust-safety", type, null, "not an event".getBytes(StandardCharsets.UTF_8));
            for (String queue : List.of("profile.trust-safety.dlq", "project.trust-safety.dlq",
                    "contribution.trust-safety.dlq")) {
                await().atMost(Duration.ofSeconds(15)).until(() -> channel.basicGet(queue, true) != null);
            }
        }
    }

    private static long handled(EntityManager em, UUID eventId) {
        return QuarkusTransaction.requiringNew().call(() -> em
                .createQuery("select count(i) from InboxMessage i where i.key.eventId = :id", Long.class)
                .setParameter("id", eventId).getSingleResult());
    }
}
