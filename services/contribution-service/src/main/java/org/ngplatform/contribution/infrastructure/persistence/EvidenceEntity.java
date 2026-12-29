package org.ngplatform.contribution.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.ngplatform.contribution.domain.EvidenceKind;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "evidence")
public class EvidenceEntity {

    @Id
    public UUID id;
    @Column(name = "contribution_id", nullable = false)
    public UUID contributionId;
    @Column(name = "version_number", nullable = false)
    public int versionNumber;
    @Enumerated(EnumType.STRING)
    public EvidenceKind kind;
    @Column(name = "external_ref")
    public String externalRef;
    public String url;
    @Column(name = "repository_id")
    public UUID repositoryId;
    @Column(name = "matched_account")
    public String matchedAccount;
    @Column(name = "machine_verified", nullable = false)
    public boolean machineVerified;
    @Column(name = "fetched_at")
    public OffsetDateTime fetchedAt;
    @Column(name = "unavailable_reason")
    public String unavailableReason;
    @Column(name = "created_at", nullable = false)
    public OffsetDateTime createdAt;
}
