package org.ngplatform.project.application.events;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.ngplatform.project.domain.ProjectRole;
import org.ngplatform.project.domain.ProjectStatus;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Event data of contracts/asyncapi.yaml; published through the outbox (LLD 6). */
public final class ProjectEvents {

    public static final String OPENED = "ProjectOpened";
    public static final String STATE_CHANGED = "ProjectStateChanged";
    public static final String MILESTONE_SIGNED_OFF = "ProjectMilestoneSignedOff";
    public static final String MEMBER_ADDED = "ProjectMemberAdded";
    public static final String MEMBER_REMOVED = "ProjectMemberRemoved";
    public static final String APPLICATION_SUBMITTED = "ApplicationSubmitted";
    public static final String APPLICATION_DECIDED = "ApplicationDecided";
    public static final String REWARD_OFFER_ADDED = "RewardOfferAdded";
    public static final String REWARD_OFFER_REMOVED = "RewardOfferRemoved";

    private ProjectEvents() {
    }

    public record ProjectOpened(UUID projectId, UUID organisationId, String title, UUID domainId,
                                List<UUID> skillIds, int capacity, OffsetDateTime openedAt) {
    }

    public record ProjectStateChanged(UUID projectId, UUID organisationId, ProjectStatus from, ProjectStatus to,
                                      String reason, UUID changedBy) {
    }

    public record ProjectMilestoneSignedOff(UUID projectId, UUID milestoneId, UUID signedOffBy,
                                            OffsetDateTime signedOffAt) {
    }

    public record ProjectMemberAdded(UUID projectId, UUID organisationId, UUID personId, ProjectRole role) {
    }

    public record ProjectMemberRemoved(UUID projectId, UUID personId, String reason) {
    }

    public record ApplicationSubmitted(UUID applicationId, UUID projectId, UUID personId, UUID ownerId) {
    }

    public record ApplicationDecided(UUID applicationId, UUID projectId, UUID personId, String decision) {
    }

    /** For reward-service: what a funder commits to and which contributions it covers (#45). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record RewardOfferAdded(UUID offerId, UUID projectId, UUID organisationId, UUID milestoneId, String type,
                                   UUID funderOrganisationId, int quantity) {
    }

    public record RewardOfferRemoved(UUID offerId, UUID projectId) {
    }
}
