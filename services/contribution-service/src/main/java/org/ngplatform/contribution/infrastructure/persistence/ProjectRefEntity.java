package org.ngplatform.contribution.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.ngplatform.contribution.domain.ProjectState;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Read model of a project (ProjectStateChanged). */
@Entity
@Table(name = "project_ref")
public class ProjectRefEntity {

    @Id
    @Column(name = "project_id")
    public UUID projectId;
    @Column(name = "organisation_id")
    public UUID organisationId;
    @Enumerated(EnumType.STRING)
    public ProjectState state;
    @Column(name = "updated_at", nullable = false)
    public OffsetDateTime updatedAt;
}
