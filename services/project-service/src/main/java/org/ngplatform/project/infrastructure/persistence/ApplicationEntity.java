package org.ngplatform.project.infrastructure.persistence;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.ngplatform.project.domain.ApplicationStatus;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "application")
public class ApplicationEntity {

    @Id
    public UUID id;
    @Column(name = "project_id", nullable = false)
    public UUID projectId;
    @Column(name = "person_id", nullable = false)
    public UUID personId;
    public String motivation;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "application_skill", joinColumns = @JoinColumn(name = "application_id"))
    @OrderColumn(name = "position")
    @Column(name = "skill_id")
    public List<UUID> skillIds = new ArrayList<>();
    @Enumerated(EnumType.STRING)
    public ApplicationStatus status;
    @Column(name = "decided_by")
    public UUID decidedBy;
    public String reason;
    @Column(name = "created_at", nullable = false)
    public OffsetDateTime createdAt;
    @Column(name = "decided_at")
    public OffsetDateTime decidedAt;
    @Column(name = "reminded_at")
    public OffsetDateTime remindedAt;
    @Version
    public long version;
}
