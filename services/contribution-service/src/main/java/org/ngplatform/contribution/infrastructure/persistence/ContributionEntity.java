package org.ngplatform.contribution.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.ngplatform.contribution.domain.ContributionStatus;
import org.ngplatform.contribution.domain.ContributionType;
import org.ngplatform.contribution.domain.Visibility;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "contribution")
public class ContributionEntity {

    @Id
    public UUID id;
    @Column(name = "contributor_id", nullable = false)
    public UUID contributorId;
    @Column(name = "project_id", nullable = false)
    public UUID projectId;
    @Column(name = "milestone_id")
    public UUID milestoneId;
    @Enumerated(EnumType.STRING)
    public ContributionType type;
    @Column(name = "current_version", nullable = false)
    public int currentVersion;
    public short level;
    @Enumerated(EnumType.STRING)
    public ContributionStatus status;
    @Enumerated(EnumType.STRING)
    public Visibility visibility;
    @Column(name = "submitted_at", nullable = false)
    public OffsetDateTime submittedAt;
    @Column(name = "verified_at")
    public OffsetDateTime verifiedAt;
    @Column(name = "reward_delivered", nullable = false)
    public boolean rewardDelivered;
    @Column(name = "created_at", nullable = false)
    public OffsetDateTime createdAt;
    @Column(name = "updated_at", nullable = false)
    public OffsetDateTime updatedAt;
    @Version
    public long version;
}
