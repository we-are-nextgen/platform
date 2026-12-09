package org.ngplatform.profile.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "block")
public class BlockEntity {

    @Id
    public UUID id;
    @Column(name = "blocker_id", nullable = false)
    public UUID blockerId;
    @Column(name = "blocked_person_id")
    public UUID blockedPersonId;
    @Column(name = "blocked_organisation_id")
    public UUID blockedOrganisationId;
    @Column(name = "created_at", nullable = false)
    public OffsetDateTime createdAt;
}
