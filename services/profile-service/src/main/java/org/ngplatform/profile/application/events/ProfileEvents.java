package org.ngplatform.profile.application.events;

import org.ngplatform.profile.domain.AccessLevel;
import org.ngplatform.profile.domain.ConsentType;
import org.ngplatform.profile.domain.MemberRole;
import org.ngplatform.profile.domain.MembershipStatus;
import org.ngplatform.profile.domain.OrganisationStatus;
import org.ngplatform.profile.domain.OrganisationType;
import org.ngplatform.profile.domain.Persona;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Event data published by profile-service, as in its asyncapi.yaml (the &lt;Event&gt;Data schemas). */
public final class ProfileEvents {

    private ProfileEvents() {
    }

    public record PersonRegistered(UUID personId, Persona persona, String locale, OffsetDateTime registeredAt) {
    }

    public record ProfileCompleted(UUID personId, UUID domainId, List<UUID> jobRoleIds, OffsetDateTime completedAt) {
    }

    public record ConsentChanged(UUID personId, ConsentType type, boolean granted, OffsetDateTime changedAt) {
    }

    public record OrganisationRegistered(UUID organisationId, String name, OrganisationType type, String country,
                                         URI website, UUID registeredBy) {
    }

    public record OrganisationChanged(UUID organisationId, String name, OrganisationType type,
                                      OrganisationStatus status) {
    }

    public record MembershipChanged(UUID organisationId, UUID personId, MemberRole role, MembershipStatus status) {
    }

    public record AccessLevelChanged(UUID organisationId, AccessLevel level, OffsetDateTime validUntil,
                                     UUID grantedBy) {
    }

    /**
     * {@code linkedAccountIds}: the GitHub accounts the person had linked, read before the account is disabled, so
     * repo-integration-service can erase what it holds about them (contract #24).
     */
    public record PersonErased(UUID personId, OffsetDateTime erasedAt, java.util.List<Long> linkedAccountIds) {
    }

    public record ContactRequested(UUID contactRequestId, UUID organisationId, UUID recruiterId, UUID personId,
                                   OffsetDateTime expiresAt) {
    }

    public record ContactRequestAccepted(UUID contactRequestId, UUID organisationId, UUID recruiterId,
                                         UUID personId) {
    }

    public record ContactRequestDeclined(UUID contactRequestId, UUID organisationId, UUID recruiterId,
                                         UUID personId) {
    }
}
