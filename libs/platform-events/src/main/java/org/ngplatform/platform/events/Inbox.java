package org.ngplatform.platform.events;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.function.Consumer;

/**
 * Idempotent consumption (LLD 6, D3). A consumer reads the envelope, then handles the event inside
 * {@link #handleOnce}: the handler and the inbox record commit together, and a redelivered event is skipped.
 *
 * <pre>{@code
 * @Incoming("reward.contribution")
 * @Blocking
 * void onContributionAttested(String json) {
 *     CloudEvent<ContributionAttestedData> event = inbox.read(json, ContributionAttestedData.class);
 *     inbox.handleOnce("reward.contribution", event, e -> rewards.earn(e.data()));
 * }
 * }</pre>
 *
 * <p>Each service module has one on its own persistence unit, qualified with {@link PlatformModule} like its
 * {@link Outbox}.
 */
public abstract class Inbox {

    private final EntityManager em;
    private final ObjectMapper mapper;

    protected Inbox(EntityManager em, ObjectMapper mapper) {
        this.em = em;
        this.mapper = mapper;
    }

    /** For CDI proxies only. */
    protected Inbox() {
        this(null, null);
    }

    /** Parses a CloudEvents envelope with typed data. Throws IllegalArgumentException when it is not valid. */
    public <T> CloudEvent<T> read(String json, Class<T> dataType) {
        JavaType type = mapper.getTypeFactory().constructParametricType(CloudEvent.class, dataType);
        try {
            CloudEvent<T> event = mapper.readValue(json, type);
            if (event.id() == null || event.type() == null || !EventTypes.isValid(event.type())) {
                throw new IllegalArgumentException("not a platform CloudEvent: missing id or bad type");
            }
            return event;
        } catch (IOException e) {
            throw new IllegalArgumentException("not a CloudEvents envelope", e);
        }
    }

    /**
     * Runs the handler unless this consumer has already handled the event.
     *
     * @return true when the handler ran, false for a duplicate
     */
    @Transactional
    public <T> boolean handleOnce(String consumer, CloudEvent<T> event, Consumer<CloudEvent<T>> handler) {
        InboxMessage.Key key = new InboxMessage.Key(event.id(), consumer);
        if (em.find(InboxMessage.class, key) != null) {
            return false;
        }
        handler.accept(event);
        InboxMessage row = new InboxMessage();
        row.key = key;
        row.type = event.type();
        row.processedAt = OffsetDateTime.now();
        em.persist(row);
        return true;
    }
}
