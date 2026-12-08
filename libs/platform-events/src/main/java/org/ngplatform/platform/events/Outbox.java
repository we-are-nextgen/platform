package org.ngplatform.platform.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * The only way to publish an event (LLD 6): the event is stored in the outbox table in the caller's
 * transaction and sent by {@link OutboxRelay} after commit. Calling it outside a transaction fails.
 */
@ApplicationScoped
public class Outbox {

    private final EntityManager em;
    private final ObjectMapper mapper;
    private final String context;
    private final String source;
    private final Clock clock;

    @Inject
    public Outbox(EntityManager em, ObjectMapper mapper, EventsConfig config,
                  @ConfigProperty(name = "platform.context") String context) {
        this(em, mapper, context, config.source(), Clock.systemUTC());
    }

    Outbox(EntityManager em, ObjectMapper mapper, String context, String source, Clock clock) {
        this.em = em;
        this.mapper = mapper;
        this.context = context;
        this.source = source;
        this.clock = clock;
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
        OffsetDateTime now = OffsetDateTime.now(clock);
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
