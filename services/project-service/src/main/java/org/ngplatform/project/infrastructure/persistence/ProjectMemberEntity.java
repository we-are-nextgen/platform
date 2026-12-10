package org.ngplatform.project.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.ngplatform.project.domain.ProjectRole;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "project_member")
public class ProjectMemberEntity {

    @Id
    public UUID id;
    @Column(name = "project_id", nullable = false)
    public UUID projectId;
    @Column(name = "person_id", nullable = false)
    public UUID personId;
    @Enumerated(EnumType.STRING)
    public ProjectRole role;
    @Column(name = "joined_at", nullable = false)
    public OffsetDateTime joinedAt;
    @Column(name = "left_at")
    public OffsetDateTime leftAt;
}
