package org.ngplatform.profile.domain;

import org.ngplatform.platform.errors.Errors;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * A recruiter's request to contact a person (LLD 23.1, D16). Contact details are released only when the
 * person accepts, as a snapshot of what they chose to share.
 */
public class ContactRequest {

    private final UUID id;
    private final UUID recruiterId;
    private final UUID organisationId;
    private final UUID personId;
    private final String message;
    private ContactStatus status;
    private String releasedEmail;
    private List<String> releasedLinks;
    private OffsetDateTime decidedAt;
    private final OffsetDateTime expiresAt;
    private long version;
    private final OffsetDateTime createdAt;

    public ContactRequest(UUID id, UUID recruiterId, UUID organisationId, UUID personId, String message,
                          ContactStatus status, String releasedEmail, List<String> releasedLinks,
                          OffsetDateTime decidedAt, OffsetDateTime expiresAt, long version, OffsetDateTime createdAt) {
        this.id = Objects.requireNonNull(id);
        this.recruiterId = recruiterId;
        this.organisationId = organisationId;
        this.personId = personId;
        this.message = message;
        this.status = status;
        this.releasedEmail = releasedEmail;
        this.releasedLinks = releasedLinks == null ? List.of() : List.copyOf(releasedLinks);
        this.decidedAt = decidedAt;
        this.expiresAt = expiresAt;
        this.version = version;
        this.createdAt = createdAt;
    }

    public static ContactRequest send(UUID id, UUID recruiterId, UUID organisationId, UUID personId, String message,
                                      OffsetDateTime now, java.time.Duration expiry) {
        return new ContactRequest(id, recruiterId, organisationId, personId, message, ContactStatus.PENDING, null,
                List.of(), null, now.plus(expiry), 0, now);
    }

    public boolean involves(UUID somePersonId) {
        return recruiterId.equals(somePersonId) || personId.equals(somePersonId);
    }

    /** The addressee accepts and chooses what to share. */
    public void accept(UUID callerPersonId, String email, List<String> links, OffsetDateTime now) {
        requireAddressee(callerPersonId);
        requirePending(now);
        status = ContactStatus.ACCEPTED;
        releasedEmail = email;
        releasedLinks = links == null ? List.of() : List.copyOf(links);
        decidedAt = now;
    }

    public void decline(UUID callerPersonId, OffsetDateTime now) {
        requireAddressee(callerPersonId);
        requirePending(now);
        status = ContactStatus.DECLINED;
        decidedAt = now;
    }

    public void withdraw(UUID callerPersonId, OffsetDateTime now) {
        if (!recruiterId.equals(callerPersonId)) {
            throw Errors.notFound(ProfileErrors.CONTACT_REQUEST_NOT_FOUND, "Not your contact request");
        }
        requirePending(now);
        status = ContactStatus.WITHDRAWN;
        decidedAt = now;
    }

    /** Pending requests past their expiry become EXPIRED (scheduled job, and lazily on any action). */
    public boolean expireIfDue(OffsetDateTime now) {
        if (status == ContactStatus.PENDING && !expiresAt.isAfter(now)) {
            status = ContactStatus.EXPIRED;
            return true;
        }
        return false;
    }

    private void requireAddressee(UUID callerPersonId) {
        if (!personId.equals(callerPersonId)) {
            throw Errors.notFound(ProfileErrors.CONTACT_REQUEST_NOT_FOUND, "Not addressed to you");
        }
    }

    private void requirePending(OffsetDateTime now) {
        expireIfDue(now);
        if (status != ContactStatus.PENDING) {
            throw Errors.conflict(ProfileErrors.INVALID_CONTACT_REQUEST_STATE, "The request is " + status);
        }
    }

    public void versionIs(long newVersion) {
        this.version = newVersion;
    }

    public UUID id() { return id; }
    public UUID recruiterId() { return recruiterId; }
    public UUID organisationId() { return organisationId; }
    public UUID personId() { return personId; }
    public String message() { return message; }
    public ContactStatus status() { return status; }
    public String releasedEmail() { return releasedEmail; }
    public List<String> releasedLinks() { return releasedLinks; }
    public OffsetDateTime decidedAt() { return decidedAt; }
    public OffsetDateTime expiresAt() { return expiresAt; }
    public long version() { return version; }
    public OffsetDateTime createdAt() { return createdAt; }
}
