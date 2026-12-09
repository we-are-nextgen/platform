package org.ngplatform.profile.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.ngplatform.profile.domain.OrganisationStatus;
import org.ngplatform.profile.domain.OrganisationType;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "organisation")
public class OrganisationEntity {

    @Id
    public UUID id;
    @Column(nullable = false)
    public String name;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    public OrganisationType type;
    @Column(name = "registration_number")
    public String registrationNumber;
    public String country;
    public String website;
    public String description;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    public OrganisationStatus status;
    @Column(name = "vetted_at")
    public OffsetDateTime vettedAt;
    @Version
    public long version;
    @Column(name = "created_at", nullable = false)
    public OffsetDateTime createdAt;
    @Column(name = "updated_at", nullable = false)
    public OffsetDateTime updatedAt;
}
