package org.ngplatform.profile.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.ngplatform.profile.domain.ContactStatus;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "contact_request")
public class ContactRequestEntity {

    @Id
    public UUID id;
    @Column(name = "recruiter_id", nullable = false)
    public UUID recruiterId;
    @Column(name = "organisation_id", nullable = false)
    public UUID organisationId;
    @Column(name = "person_id", nullable = false)
    public UUID personId;
    @Column(nullable = false)
    public String message;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    public ContactStatus status;
    @Column(name = "released_email")
    public String releasedEmail;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "released_links")
    public List<String> releasedLinks = new ArrayList<>();
    @Column(name = "decided_at")
    public OffsetDateTime decidedAt;
    @Column(name = "expires_at", nullable = false)
    public OffsetDateTime expiresAt;
    @Version
    public long version;
    @Column(name = "created_at", nullable = false)
    public OffsetDateTime createdAt;
}
