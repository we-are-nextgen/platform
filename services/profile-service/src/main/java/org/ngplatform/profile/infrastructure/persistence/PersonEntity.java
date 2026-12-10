package org.ngplatform.profile.infrastructure.persistence;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.ngplatform.profile.domain.Persona;
import org.ngplatform.profile.domain.PersonStatus;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "person")
public class PersonEntity {

    @Id
    public UUID id;
    @Column(name = "keycloak_subject", nullable = false, unique = true)
    public String keycloakSubject;
    @Column(name = "display_name", nullable = false)
    public String displayName;
    public String headline;
    public String bio;
    public String country;
    public String city;
    @Column(name = "photo_url")
    public String photoUrl;
    @Column(nullable = false)
    public String locale;
    @Column(name = "time_zone", nullable = false)
    public String timeZone;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    public Persona persona;
    @Column(name = "domain_id")
    public UUID domainId;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "person_job_role", joinColumns = @JoinColumn(name = "person_id"))
    @Column(name = "job_role_id")
    public List<UUID> jobRoleIds = new ArrayList<>();
    @Column(name = "adult_declared_at")
    public OffsetDateTime adultDeclaredAt;
    @Column(name = "terms_version")
    public String termsVersion;
    @Column(name = "terms_accepted_at")
    public OffsetDateTime termsAcceptedAt;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    public PersonStatus status;
    @Column(name = "profile_completed_at")
    public OffsetDateTime profileCompletedAt;
    @Version
    public long version;
    @Column(name = "created_at", nullable = false)
    public OffsetDateTime createdAt;
    @Column(name = "updated_at", nullable = false)
    public OffsetDateTime updatedAt;
}
