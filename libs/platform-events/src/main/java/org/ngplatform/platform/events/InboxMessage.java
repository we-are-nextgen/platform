package org.ngplatform.platform.events;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/** Record that a consumer has handled an event, so a redelivery is skipped (D3). */
@Entity
@Table(name = "inbox")
public class InboxMessage {

    @EmbeddedId
    public Key key;

    @Column(nullable = false, length = 200)
    public String type;

    @Column(name = "processed_at", nullable = false)
    public OffsetDateTime processedAt;

    @Embeddable
    public static class Key implements Serializable {

        @Column(name = "event_id", nullable = false)
        public UUID eventId;

        @Column(nullable = false, length = 100)
        public String consumer;

        public Key() {
        }

        public Key(UUID eventId, String consumer) {
            this.eventId = eventId;
            this.consumer = consumer;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && Objects.equals(eventId, k.eventId) && Objects.equals(consumer, k.consumer);
        }

        @Override
        public int hashCode() {
            return Objects.hash(eventId, consumer);
        }
    }
}
