package org.ngplatform.contribution.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "idempotency_key")
public class IdempotencyKeyEntity {

    /** Key, operation and caller hashed together, so the same key from two callers never collides. */
    @Id
    public String id;
    @Column(name = "result_id", nullable = false)
    public UUID resultId;
    @Column(name = "created_at", nullable = false)
    public OffsetDateTime createdAt;
}
