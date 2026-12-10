package org.ngplatform.project.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "review_note")
public class ReviewNoteEntity {

    @Id
    public UUID id;
    @Column(name = "project_id", nullable = false)
    public UUID projectId;
    @Column(name = "moderator_subject", nullable = false)
    public String moderatorSubject;
    public String reasons;
    @Column(name = "created_at", nullable = false)
    public OffsetDateTime createdAt;
}
