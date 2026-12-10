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
import org.ngplatform.project.domain.ProjectStatus;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "project")
public class ProjectEntity {

    @Id
    public UUID id;
    @Column(name = "organisation_id", nullable = false)
    public UUID organisationId;
    @Column(name = "owner_id", nullable = false)
    public UUID ownerId;
    public String title;
    public String summary;
    public String description;
    @Column(name = "domain_id")
    public UUID domainId;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "project_skill", joinColumns = @JoinColumn(name = "project_id"))
    @OrderColumn(name = "position")
    @Column(name = "skill_id")
    public List<UUID> skillIds = new ArrayList<>();
    public int capacity;
    @Column(name = "payment_terms")
    public String paymentTerms;
    @Column(name = "agreement_template_version")
    public String agreementTemplateVersion;
    @Column(name = "starts_on")
    public LocalDate startsOn;
    @Column(name = "ends_on")
    public LocalDate endsOn;
    @Enumerated(EnumType.STRING)
    public ProjectStatus status;
    @Enumerated(EnumType.STRING)
    @Column(name = "paused_from")
    public ProjectStatus pausedFrom;
    @Column(name = "pause_reason")
    public String pauseReason;
    public boolean suspended;
    @Column(name = "last_activity_at", nullable = false)
    public OffsetDateTime lastActivityAt;
    @Column(name = "inactivity_warned_at")
    public OffsetDateTime inactivityWarnedAt;
    @Column(name = "created_at", nullable = false)
    public OffsetDateTime createdAt;
    @Column(name = "updated_at", nullable = false)
    public OffsetDateTime updatedAt;
    @Version
    public long version;
}
