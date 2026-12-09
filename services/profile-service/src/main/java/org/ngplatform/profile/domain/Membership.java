package org.ngplatform.profile.domain;

import org.ngplatform.platform.errors.Errors;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/** A person's role in an organisation. Invited by person ID or email; the invitee accepts (LLD 23.1). */
public class Membership {

    private final UUID id;
    private final UUID organisationId;
    private UUID personId;
    private final String invitedEmail;
    private final MemberRole role;
    private MembershipStatus status;
    private final UUID invitedBy;
    private final OffsetDateTime createdAt;

    public Membership(UUID id, UUID organisationId, UUID personId, String invitedEmail, MemberRole role,
                      MembershipStatus status, UUID invitedBy, OffsetDateTime createdAt) {
        this.id = Objects.requireNonNull(id);
        this.organisationId = Objects.requireNonNull(organisationId);
        this.personId = personId;
        this.invitedEmail = invitedEmail;
        this.role = Objects.requireNonNull(role);
        this.status = Objects.requireNonNull(status);
        this.invitedBy = invitedBy;
        this.createdAt = createdAt;
    }

    /** The person who registers an organisation becomes its first owner. */
    public static Membership founder(UUID id, UUID organisationId, UUID personId, OffsetDateTime now) {
        return new Membership(id, organisationId, personId, null, MemberRole.OWNER, MembershipStatus.ACTIVE, null, now);
    }

    public static Membership invite(UUID id, UUID organisationId, UUID personId, String email, MemberRole role,
                                    UUID invitedBy, OffsetDateTime now) {
        if (personId == null && (email == null || email.isBlank())) {
            throw Errors.validation(java.util.List.of(new org.ngplatform.platform.errors.FieldError(
                    "personId", "REQUIRED", "Give a person ID or an email address")));
        }
        String normalised = email == null ? null : email.trim().toLowerCase(java.util.Locale.ROOT);
        return new Membership(id, organisationId, personId, normalised, role, MembershipStatus.INVITED, invitedBy, now);
    }

    /** True when this invitation is addressed to the caller, by person ID or by the email in the token. */
    public boolean isAddressedTo(UUID callerPersonId, String callerEmail) {
        if (status != MembershipStatus.INVITED) {
            return false;
        }
        if (personId != null) {
            return personId.equals(callerPersonId);
        }
        return callerEmail != null && invitedEmail != null && invitedEmail.equalsIgnoreCase(callerEmail.trim());
    }

    public void accept(UUID callerPersonId) {
        requireInvited();
        personId = callerPersonId;
        status = MembershipStatus.ACTIVE;
    }

    public void decline() {
        requireInvited();
        status = MembershipStatus.REMOVED;
    }

    public void remove() {
        status = MembershipStatus.REMOVED;
    }

    public boolean isActiveOwner() {
        return status == MembershipStatus.ACTIVE && role == MemberRole.OWNER;
    }

    public boolean isOpen() {
        return status != MembershipStatus.REMOVED;
    }

    private void requireInvited() {
        if (status != MembershipStatus.INVITED) {
            throw Errors.notFound(ProfileErrors.INVITATION_NOT_FOUND, "No open invitation");
        }
    }

    public UUID id() { return id; }
    public UUID organisationId() { return organisationId; }
    public UUID personId() { return personId; }
    public String invitedEmail() { return invitedEmail; }
    public MemberRole role() { return role; }
    public MembershipStatus status() { return status; }
    public UUID invitedBy() { return invitedBy; }
    public OffsetDateTime createdAt() { return createdAt; }
}
