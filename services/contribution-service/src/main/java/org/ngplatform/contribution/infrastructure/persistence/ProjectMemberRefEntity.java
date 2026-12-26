package org.ngplatform.contribution.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.ngplatform.contribution.domain.ProjectRole;

import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Read model of a project member (ProjectMemberAdded, ProjectMemberRemoved). */
@Entity
@Table(name = "project_member_ref")
public class ProjectMemberRefEntity {

    @Embeddable
    public record Key(@Column(name = "project_id") UUID projectId, @Column(name = "person_id") UUID personId)
            implements Serializable {
    }

    @EmbeddedId
    public Key key;
    @Enumerated(EnumType.STRING)
    public ProjectRole role;
    public boolean active;
    @Column(name = "updated_at", nullable = false)
    public OffsetDateTime updatedAt;
}
