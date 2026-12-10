package org.ngplatform.profile.domain;

import org.ngplatform.platform.errors.Errors;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * A person on the platform (LLD 23.1). Created from the token on the first GET /me. Consents are private
 * by default; profile completion is recorded once; erasure removes personal fields and keeps the ID so
 * records elsewhere stay anonymised.
 */
public class Person {

    public static final String ERASED_NAME = "Erased person";

    private final UUID id;
    private final String keycloakSubject;
    private String displayName;
    private String headline;
    private String bio;
    private String country;
    private String city;
    private String photoUrl;
    private String locale;
    private String timeZone;
    private Persona persona;
    private UUID domainId;
    private List<UUID> jobRoleIds;
    private OffsetDateTime adultDeclaredAt;
    private String termsVersion;
    private OffsetDateTime termsAcceptedAt;
    private PersonStatus status;
    private OffsetDateTime profileCompletedAt;
    private final Map<ConsentType, Consent> consents;
    private final List<Consent> newConsents = new ArrayList<>();
    private long version;
    private final OffsetDateTime createdAt;

    @SuppressWarnings("java:S107") // the full state, used by the repository to restore a person
    public Person(UUID id, String keycloakSubject, String displayName, String headline, String bio, String country,
                  String city, String photoUrl, String locale, String timeZone, Persona persona, UUID domainId,
                  List<UUID> jobRoleIds, OffsetDateTime adultDeclaredAt, String termsVersion,
                  OffsetDateTime termsAcceptedAt, PersonStatus status, OffsetDateTime profileCompletedAt,
                  List<Consent> currentConsents, long version, OffsetDateTime createdAt) {
        this.id = Objects.requireNonNull(id);
        this.keycloakSubject = Objects.requireNonNull(keycloakSubject);
        this.displayName = displayName;
        this.headline = headline;
        this.bio = bio;
        this.country = country;
        this.city = city;
        this.photoUrl = photoUrl;
        this.locale = locale;
        this.timeZone = timeZone;
        this.persona = persona;
        this.domainId = domainId;
        this.jobRoleIds = jobRoleIds == null ? new ArrayList<>() : new ArrayList<>(jobRoleIds);
        this.adultDeclaredAt = adultDeclaredAt;
        this.termsVersion = termsVersion;
        this.termsAcceptedAt = termsAcceptedAt;
        this.status = status;
        this.profileCompletedAt = profileCompletedAt;
        this.consents = new EnumMap<>(ConsentType.class);
        if (currentConsents != null) {
            currentConsents.forEach(c -> this.consents.put(c.type(), c));
        }
        this.version = version;
        this.createdAt = createdAt;
    }

    /** First sign-in. Every consent starts as not granted. */
    public static Person register(UUID id, String keycloakSubject, String displayName, Persona persona,
                                  String locale, String timeZone, OffsetDateTime now) {
        String name = displayName == null || displayName.isBlank() ? "New member" : displayName;
        return new Person(id, keycloakSubject, name, null, null, null, null, null, locale, timeZone,
                persona == null ? Persona.IT_PROFESSIONAL : persona, null, List.of(), null, null, null,
                PersonStatus.ACTIVE, null, List.of(), 0, now);
    }

    /**
     * Applies the changes.
     *
     * @return true when this update completed the profile for the first time (publish ProfileCompleted)
     */
    public boolean update(ProfileUpdate u, OffsetDateTime now) {
        requireActive();
        if (u.displayName() != null) displayName = u.displayName();
        if (u.headline() != null) headline = u.headline();
        if (u.bio() != null) bio = u.bio();
        if (u.country() != null) country = u.country();
        if (u.city() != null) city = u.city();
        if (u.photoUrl() != null) photoUrl = u.photoUrl();
        if (u.locale() != null) locale = u.locale();
        if (u.timeZone() != null) timeZone = u.timeZone();
        if (u.persona() != null) persona = u.persona();
        if (u.domainId() != null) domainId = u.domainId();
        if (u.jobRoleIds() != null) jobRoleIds = new ArrayList<>(u.jobRoleIds());
        if (Boolean.TRUE.equals(u.adultDeclared()) && adultDeclaredAt == null) adultDeclaredAt = now;
        if (u.termsVersion() != null && !u.termsVersion().equals(termsVersion)) {
            termsVersion = u.termsVersion();
            termsAcceptedAt = now;
        }
        if (profileCompletedAt == null && isComplete()) {
            profileCompletedAt = now;
            return true;
        }
        return false;
    }

    /** Display name, headline, persona, domain and at least one job role (LLD 23.1). */
    public boolean isComplete() {
        return notBlank(displayName) && notBlank(headline) && persona != null && domainId != null
                && !jobRoleIds.isEmpty();
    }

    /**
     * Records consent decisions. Only real changes are stored.
     *
     * @return the consents that changed (publish ConsentChanged for each)
     */
    public List<Consent> changeConsents(Map<ConsentType, Boolean> decisions, OffsetDateTime now) {
        requireActive();
        List<Consent> changed = new ArrayList<>();
        decisions.forEach((type, granted) -> {
            if (granted == null || granted == hasConsent(type)) {
                return;
            }
            Consent consent = new Consent(type, granted, now);
            consents.put(type, consent);
            newConsents.add(consent);
            changed.add(consent);
        });
        return changed;
    }

    public boolean hasConsent(ConsentType type) {
        Consent c = consents.get(type);
        return c != null && c.granted();
    }

    /** Removes personal fields and withdraws every consent (LLD 23.1, erasure). */
    public void erase(OffsetDateTime now) {
        if (status == PersonStatus.ERASED) {
            return;
        }
        for (ConsentType type : ConsentType.values()) {
            if (hasConsent(type)) {
                Consent withdrawn = new Consent(type, false, now);
                consents.put(type, withdrawn);
                newConsents.add(withdrawn);
            }
        }
        displayName = ERASED_NAME;
        headline = null;
        bio = null;
        country = null;
        city = null;
        photoUrl = null;
        domainId = null;
        jobRoleIds = new ArrayList<>();
        status = PersonStatus.ERASED;
    }

    /** A REMOVAL sanction from trust-safety-service. */
    public void suspend() {
        if (status == PersonStatus.ACTIVE) {
            status = PersonStatus.SUSPENDED;
        }
    }

    public void requireActive() {
        if (status != PersonStatus.ACTIVE) {
            throw Errors.notFound(ProfileErrors.PROFILE_NOT_FOUND, "The profile is not active");
        }
    }

    /** Consent rows added since the person was loaded; the repository appends them. */
    public List<Consent> takeNewConsents() {
        List<Consent> taken = List.copyOf(newConsents);
        newConsents.clear();
        return taken;
    }

    public void versionIs(long newVersion) {
        this.version = newVersion;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    public UUID id() { return id; }
    public String keycloakSubject() { return keycloakSubject; }
    public String displayName() { return displayName; }
    public String headline() { return headline; }
    public String bio() { return bio; }
    public String country() { return country; }
    public String city() { return city; }
    public String photoUrl() { return photoUrl; }
    public String locale() { return locale; }
    public String timeZone() { return timeZone; }
    public Persona persona() { return persona; }
    public UUID domainId() { return domainId; }
    public List<UUID> jobRoleIds() { return List.copyOf(jobRoleIds); }
    public OffsetDateTime adultDeclaredAt() { return adultDeclaredAt; }
    public String termsVersion() { return termsVersion; }
    public OffsetDateTime termsAcceptedAt() { return termsAcceptedAt; }
    public PersonStatus status() { return status; }
    public OffsetDateTime profileCompletedAt() { return profileCompletedAt; }
    public List<Consent> consents() { return List.copyOf(consents.values()); }
    public long version() { return version; }
    public OffsetDateTime createdAt() { return createdAt; }
}
