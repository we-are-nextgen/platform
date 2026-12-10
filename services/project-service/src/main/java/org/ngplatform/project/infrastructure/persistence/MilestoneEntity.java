package org.ngplatform.project.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.ngplatform.project.domain.MilestoneStatus;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "milestone")
public class MilestoneEntity {

    @Id
    public UUID id;
    @Column(name = "project_id", nullable = false)
    public UUID projectId;
    public int position;
    public String title;
    public String description;
    @Column(name = "due_on")
    public LocalDate dueOn;
    public int weight;
    @Enumerated(EnumType.STRING)
    public MilestoneStatus status;
    @Column(name = "signed_off_by")
    public UUID signedOffBy;
    @Column(name = "signed_off_at")
    public OffsetDateTime signedOffAt;
}
