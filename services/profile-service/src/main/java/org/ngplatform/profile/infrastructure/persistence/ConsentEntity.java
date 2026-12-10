package org.ngplatform.profile.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.ngplatform.profile.domain.ConsentType;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Append-only consent history; never updated or deleted. */
@Entity
@Table(name = "consent")
public class ConsentEntity {

    @Id
    public UUID id;
    @Column(name = "person_id", nullable = false)
    public UUID personId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    public ConsentType type;
    @Column(nullable = false)
    public boolean granted;
    @Column(name = "changed_at", nullable = false)
    public OffsetDateTime changedAt;
}
