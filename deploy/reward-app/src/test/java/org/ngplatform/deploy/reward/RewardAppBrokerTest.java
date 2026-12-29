package org.ngplatform.deploy.reward;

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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Against a real RabbitMQ: reward-app publishes to platform.reward only, and its four queues are bound. A message it
 * cannot read ends in the queue's dead letter queue.
 */
@QuarkusTest
@TestProfile(RewardAppBrokerTest.RealBroker.class)
class RewardAppBrokerTest {

    public static class RealBroker implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            Map<String, String> config = new HashMap<>();
            config.put("quarkus.rabbitmq.devservices.enabled", "true");
            for (String in : List.of("contribution", "trust-safety", "project", "profile")) {
                config.put("mp.messaging.incoming.reward-" + in + "-events.connector", "smallrye-rabbitmq");
            }
            config.put("mp.messaging.outgoing.reward-events-out.connector", "smallrye-rabbitmq");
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

    @PersistenceUnit("reward")
    EntityManager reward;

    @Test
    void ownExchangeOutAndOwnQueuesIn() throws Exception {
        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(host);
        factory.setPort(port);
        factory.setUsername(username);
        factory.setPassword(password);
        try (Connection connection = factory.newConnection(); Channel channel = connection.createChannel()) {
            channel.exchangeDeclare("platform.reward", "topic", true);
            channel.queueDeclare("probe.reward", false, false, true, null);
            channel.queueBind("probe.reward", "platform.reward", "#");
            Outbox outbox = outboxes.get(0);
            QuarkusTransaction.requiringNew().run(() -> outbox.publish("ModuleChecked", null, Map.of("module", "reward")));
            GetResponse message = await().atMost(Duration.ofSeconds(15))
                    .until(() -> channel.basicGet("probe.reward", true), m -> m != null);
            assertEquals("platform.reward.module-checked.v1", message.getEnvelope().getRoutingKey());
            assertTrue(new String(message.getBody(), StandardCharsets.UTF_8).contains("/platform/reward-service"));

            for (String queue : List.of("reward.contribution", "reward.trust-safety", "reward.project",
                    "reward.profile")) {
                channel.queueDeclarePassive(queue);
            }

            UUID eventId = UUID.randomUUID();
            String type = "platform.contribution.rejected.v1";
            channel.basicPublish("platform.contribution", type,
                    new AMQP.BasicProperties.Builder().contentType("application/cloudevents+json").build(), """
                            {"specversion":"1.0","id":"%s","source":"/platform/contribution-service","type":"%s",
                             "time":"%s","datacontenttype":"application/json",
                             "data":{"contributionId":"%s","contributorId":"%s","projectId":"%s"}}
                            """.formatted(eventId, type, OffsetDateTime.now(), UUID.randomUUID(), UUID.randomUUID(),
                            UUID.randomUUID()).getBytes(StandardCharsets.UTF_8));
            await().atMost(Duration.ofSeconds(15)).until(() -> QuarkusTransaction.requiringNew().call(() -> reward
                    .createQuery("select count(i) from InboxMessage i where i.key.eventId = :id", Long.class)
                    .setParameter("id", eventId).getSingleResult()) == 1);

            channel.basicPublish("platform.contribution", type, null, "not an event".getBytes(StandardCharsets.UTF_8));
            await().atMost(Duration.ofSeconds(15)).until(() -> channel.basicGet("reward.contribution.dlq", true) != null);
        }
    }
}
