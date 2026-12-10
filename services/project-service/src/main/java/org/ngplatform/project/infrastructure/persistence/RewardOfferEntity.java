package org.ngplatform.project.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.ngplatform.project.domain.OfferStatus;
import org.ngplatform.project.domain.RewardType;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "reward_offer")
public class RewardOfferEntity {

    @Id
    public UUID id;
    @Column(name = "project_id", nullable = false)
    public UUID projectId;
    @Column(name = "milestone_id")
    public UUID milestoneId;
    @Enumerated(EnumType.STRING)
    public RewardType type;
    @Column(name = "funder_organisation_id", nullable = false)
    public UUID funderOrganisationId;
    @Column(name = "approx_value")
    public BigDecimal approxValue;
    public String currency;
    public int quantity;
    @Enumerated(EnumType.STRING)
    public OfferStatus status;
}
