package org.ngplatform.platform.events;

import io.quarkus.scheduler.Scheduled;
import io.smallrye.reactive.messaging.MutinyEmitter;
import io.smallrye.reactive.messaging.rabbitmq.OutgoingRabbitMQMetadata;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Message;
import org.eclipse.microprofile.reactive.messaging.Metadata;
import org.jboss.logging.Logger;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Sends outbox rows to RabbitMQ in creation order (LLD 6). Rows are locked with SKIP LOCKED, so several
 * pods can relay at once without sending a row twice. The routing key is the event type; the exchange is
 * configured on the channel {@value #CHANNEL}. A failed send stays in the outbox and is retried on the next run.
 */
@ApplicationScoped
public class OutboxRelay {

    public static final String CHANNEL = "platform-events-out";

    private static final Logger LOG = Logger.getLogger(OutboxRelay.class);
    private static final Duration SEND_TIMEOUT = Duration.ofSeconds(10);

    private final EntityManager em;
    private final MutinyEmitter<String> emitter;
    private final EventsConfig config;

    @Inject
    public OutboxRelay(EntityManager em, @Channel(CHANNEL) MutinyEmitter<String> emitter, EventsConfig config) {
        this.em = em;
        this.emitter = emitter;
        this.config = config;
    }

    @Scheduled(every = "${platform.events.relay-interval:0.5s}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    @Transactional
    void relay() {
        List<OutboxMessage> batch = em.createQuery(
                        "from OutboxMessage where publishedAt is null order by createdAt", OutboxMessage.class)
                .setMaxResults(config.relayBatchSize())
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .setHint("jakarta.persistence.lock.timeout", -2) // -2 = SKIP LOCKED in Hibernate
                .getResultList();
        for (OutboxMessage row : batch) {
            try {
                send(row);
                row.publishedAt = OffsetDateTime.now();
                row.lastError = null;
            } catch (RuntimeException e) {
                row.attempts++;
                row.lastError = truncate(e.toString());
                LOG.warnf("Outbox event %s (%s) not sent, attempt %d: %s", row.id, row.type, row.attempts, e);
                break; // keep order: stop at the first failure and retry next run
            }
        }
    }

    @Scheduled(cron = "${platform.events.cleanup-cron:0 17 3 * * ?}")
    @Transactional
    void cleanUp() {
        OffsetDateTime outboxLimit = OffsetDateTime.now().minus(config.outboxRetention());
        OffsetDateTime inboxLimit = OffsetDateTime.now().minus(config.inboxRetention());
        em.createQuery("delete from OutboxMessage where publishedAt < :limit")
                .setParameter("limit", outboxLimit).executeUpdate();
        em.createQuery("delete from InboxMessage where processedAt < :limit")
                .setParameter("limit", inboxLimit).executeUpdate();
    }

    private void send(OutboxMessage row) {
        OutgoingRabbitMQMetadata metadata = OutgoingRabbitMQMetadata.builder()
                .withRoutingKey(row.type)
                .withContentType(CloudEvent.CONTENT_TYPE)
                .withMessageId(row.id.toString())
                .withDeliveryMode(2) // persistent
                .build();
        emitter.sendMessageAndAwait(Message.of(row.envelope, Metadata.of(metadata)));
    }

    private static String truncate(String s) {
        return s.length() <= 1000 ? s : s.substring(0, 1000);
    }
}
