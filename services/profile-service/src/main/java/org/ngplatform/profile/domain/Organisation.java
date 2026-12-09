package org.ngplatform.profile.domain;

import org.ngplatform.platform.errors.Errors;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * A startup, recruiting company or open-source project (LLD 23.1). Starts PENDING_VETTING; only a VETTED
 * organisation can open projects, fund rewards or send contact requests.
 */
public class Organisation {

    private final UUID id;
    private String name;
    private final OrganisationType type;
    private String registrationNumber;
    private String country;
    private String website;
    private String description;
    private OrganisationStatus status;
    private OffsetDateTime vettedAt;
    private long version;
    private final OffsetDateTime createdAt;

    public Organisation(UUID id, String name, OrganisationType type, String registrationNumber, String country,
                        String website, String description, OrganisationStatus status, OffsetDateTime vettedAt,
                        long version, OffsetDateTime createdAt) {
        this.id = Objects.requireNonNull(id);
        this.name = name;
        this.type = type;
        this.registrationNumber = registrationNumber;
        this.country = country;
        this.website = website;
        this.description = description;
        this.status = status;
        this.vettedAt = vettedAt;
        this.version = version;
        this.createdAt = createdAt;
    }

    public static Organisation register(UUID id, OrganisationDraft d, OffsetDateTime now) {
        return new Organisation(id, d.name(), d.type(), d.registrationNumber(), d.country(), d.website(),
                d.description(), OrganisationStatus.PENDING_VETTING, null, 0, now);
    }

    public void update(OrganisationDraft d) {
        if (status == OrganisationStatus.SUSPENDED) {
            throw Errors.forbidden("FORBIDDEN", "The organisation is suspended");
        }
        if (d.name() != null) name = d.name();
        if (d.registrationNumber() != null) registrationNumber = d.registrationNumber();
        if (d.country() != null) country = d.country();
        if (d.website() != null) website = d.website();
        if (d.description() != null) description = d.description();
    }

    /** Outcome of the vetting case in trust-safety-service. Repeated outcomes are ignored. */
    public boolean applyVetting(boolean vetted, OffsetDateTime now) {
        OrganisationStatus next = vetted ? OrganisationStatus.VETTED : OrganisationStatus.REJECTED;
        if (status == next || status == OrganisationStatus.SUSPENDED) {
            return false;
        }
        status = next;
        vettedAt = vetted ? now : null;
        return true;
    }

    public boolean suspend() {
        if (status == OrganisationStatus.SUSPENDED) {
            return false;
        }
        status = OrganisationStatus.SUSPENDED;
        return true;
    }

    public void requireVetted() {
        if (status != OrganisationStatus.VETTED) {
            throw Errors.conflict(ProfileErrors.ORGANISATION_NOT_VETTED, "The organisation is not vetted");
        }
    }

    public void versionIs(long newVersion) {
        this.version = newVersion;
    }

    public UUID id() { return id; }
    public String name() { return name; }
    public OrganisationType type() { return type; }
    public String registrationNumber() { return registrationNumber; }
    public String country() { return country; }
    public String website() { return website; }
    public String description() { return description; }
    public OrganisationStatus status() { return status; }
    public OffsetDateTime vettedAt() { return vettedAt; }
    public long version() { return version; }
    public OffsetDateTime createdAt() { return createdAt; }
}
