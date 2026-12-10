package org.ngplatform.project.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Local copy of an organisation's name and status (OrganisationChanged). */
@Entity
@Table(name = "organisation")
public class OrganisationEntity {

    @Id
    public UUID id;
    public String name;
    public String status;
    @Column(name = "updated_at", nullable = false)
    public OffsetDateTime updatedAt;
}
