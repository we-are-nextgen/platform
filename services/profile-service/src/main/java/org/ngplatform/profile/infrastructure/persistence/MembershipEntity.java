package org.ngplatform.profile.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.ngplatform.profile.domain.MemberRole;
import org.ngplatform.profile.domain.MembershipStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "membership")
public class MembershipEntity {

    @Id
    public UUID id;
    @Column(name = "organisation_id", nullable = false)
    public UUID organisationId;
    @Column(name = "person_id")
    public UUID personId;
    @Column(name = "invited_email")
    public String invitedEmail;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    public MemberRole role;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    public MembershipStatus status;
    @Column(name = "invited_by")
    public UUID invitedBy;
    @Column(name = "created_at", nullable = false)
    public OffsetDateTime createdAt;
}
