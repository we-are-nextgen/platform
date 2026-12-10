package org.ngplatform.profile.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.ngplatform.profile.domain.AccessLevel;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Append-only (D17). */
@Entity
@Table(name = "access_level_grant")
public class AccessLevelGrantEntity {

    @Id
    public UUID id;
    @Column(name = "organisation_id", nullable = false)
    public UUID organisationId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    public AccessLevel level;
    @Column(nullable = false)
    public String source;
    @Column(name = "granted_by", nullable = false)
    public UUID grantedBy;
    @Column(nullable = false)
    public String reason;
    @Column(name = "valid_from", nullable = false)
    public OffsetDateTime validFrom;
    @Column(name = "valid_until")
    public OffsetDateTime validUntil;
}
