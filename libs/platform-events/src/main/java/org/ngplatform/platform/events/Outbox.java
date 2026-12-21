package org.ngplatform.platform.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.smallrye.reactive.messaging.MutinyEmitter;
import io.smallrye.reactive.messaging.rabbitmq.OutgoingRabbitMQMetadata;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.reactive.messaging.Message;
import org.eclipse.microprofile.reactive.messaging.Metadata;
import org.jboss.logging.Logger;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * The only way to publish an event (LLD 6): the event is stored in the outbox table in the caller's
 * transaction and sent by {@link OutboxRelay} after commit. Calling it outside a transaction fails.
 *
 * <p>Each service module has one, on its own persistence unit and its own channel (D37):
 *
 * <pre>{@code
 * @ApplicationScoped
 * @PlatformModule("project")
 * public class ModuleOutbox extends Outbox {
 *     @Inject
 *     public ModuleOutbox(@PersistenceUnit("project") EntityManager em, ObjectMapper mapper,
 *                         @Channel("project-events-out") MutinyEmitter<String> emitter) {
 *         super("project", "project-service", em, mapper, emitter);
 *     }
 * }
 * }</pre>
 */
public abstract class Outbox {

    private static final Logger LOG = Logger.getLogger(Outbox.class);

    private final String context;
    private final String source;
    private final EntityManager em;
    private final ObjectMapper mapper;
    private final MutinyEmitter<String> emitter;

    /**
     * @param context the module's context, the second part of its event types, for example "project"
     * @param service the service name, for the CloudEvents source, for example "project-service"
     * @param em      the entity manager of the module's own persistence unit
     * @param emitter the module's outgoing channel, bound to exchange platform.&lt;context&gt;
     */
    protected Outbox(String context, String service, EntityManager em, ObjectMapper mapper,
                     MutinyEmitter<String> emitter) {
        this.context = context;
        this.source = "/platform/" + service;
        this.em = em;
        this.mapper = mapper;
        this.emitter = emitter;
    }

    /** For CDI proxies only. */
    protected Outbox() {
        this(null, null, null, null, null);
    }

    public String context() {
        return context;
    }

    /**
     * Stores the event for publishing.
     *
     * @param eventName the event name from asyncapi.yaml, for example "ContributionAttested"
     * @param subject   the ID of the aggregate the event is about
     * @param data      the event data
     * @return the event ID
     */
    @Transactional(Transactional.TxType.MANDATORY)
    public UUID publish(String eventName, Object subject, Object data) {
        String type = EventTypes.type(context, eventName);
        UUID id = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now();
        CloudEvent<Object> event = CloudEvent.of(id, source, type,
                subject == null ? null : subject.toString(), now, traceparent(), data);

        OutboxMessage row = new OutboxMessage();
        row.id = id;
        row.type = type;
        row.subject = event.subject();
        row.envelope = toJson(event);
        row.createdAt = now;
        em.persist(row);
        return id;
    }

    /**
     * Sends waiting rows in creation order; called by {@link OutboxRelay}. Rows are locked with SKIP LOCKED, so
     * several pods can relay at once without sending a row twice. A failed send stays in the outbox.
     */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void relay(int batchSize) {
        List<OutboxMessage> batch = em.createQuery(
                        "from OutboxMessage where publishedAt is null order by createdAt", OutboxMessage.class)
                .setMaxResults(batchSize)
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

    /** Deletes published events and handled-event records older than the limits; called by {@link OutboxRelay}. */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void cleanUp(OffsetDateTime outboxLimit, OffsetDateTime inboxLimit) {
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

    private String toJson(CloudEvent<Object> event) {
        try {
            return mapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("event data cannot be written as JSON: " + event.type(), e);
        }
    }

    private static String traceparent() {
        SpanContext span = Span.current().getSpanContext();
        if (!span.isValid()) {
            return null;
        }
        return "00-" + span.getTraceId() + "-" + span.getSpanId() + "-" + span.getTraceFlags().asHex();
    }
}
