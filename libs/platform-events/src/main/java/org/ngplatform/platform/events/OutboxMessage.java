package org.ngplatform.platform.events;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * One event waiting to be published, written in the same transaction as the state change (D3).
 * Table created by db/platform/V0_0_1__outbox_inbox.sql in the service's own schema.
 */
@Entity
@Table(name = "outbox")
public class OutboxMessage {

    @Id
    public UUID id;

    @Column(nullable = false, length = 200)
    public String type;

    @Column(length = 200)
    public String subject;

    /** The complete CloudEvents envelope as JSON. */
    @Column(nullable = false, columnDefinition = "text")
    public String envelope;

    @Column(name = "created_at", nullable = false)
    public OffsetDateTime createdAt;

    @Column(name = "published_at")
    public OffsetDateTime publishedAt;

    @Column(nullable = false)
    public int attempts;

    @Column(name = "last_error", length = 1000)
    public String lastError;
}
