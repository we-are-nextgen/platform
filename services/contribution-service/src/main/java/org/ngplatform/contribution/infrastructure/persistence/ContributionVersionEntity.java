package org.ngplatform.contribution.infrastructure.persistence;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "contribution_version")
public class ContributionVersionEntity {

    @Embeddable
    public record Key(@Column(name = "contribution_id") UUID contributionId, @Column(name = "number") int number)
            implements Serializable {
    }

    @EmbeddedId
    public Key key;
    public String title;
    public String scope;
    public String outcome;
    @Column(name = "started_on")
    public LocalDate startedOn;
    @Column(name = "ended_on")
    public LocalDate endedOn;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "contribution_version_skill", joinColumns = {
            @JoinColumn(name = "contribution_id", referencedColumnName = "contribution_id"),
            @JoinColumn(name = "number", referencedColumnName = "number")})
    @OrderColumn(name = "position")
    @Column(name = "skill_id")
    public List<UUID> skillIds = new ArrayList<>();
    @Column(name = "created_by", nullable = false)
    public UUID createdBy;
    @Column(name = "created_at", nullable = false)
    public OffsetDateTime createdAt;
}
