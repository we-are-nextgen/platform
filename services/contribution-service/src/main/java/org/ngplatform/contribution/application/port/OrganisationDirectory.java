package org.ngplatform.contribution.application.port;

import java.util.Set;
import java.util.UUID;

/**
 * Read models about organisations and funding, filled from profile-service and reward-service events
 * (LLD 23.3). Every write is idempotent.
 */
public interface OrganisationDirectory {

    /** True when the organisation's last known status is VETTED. */
    boolean vetted(UUID organisationId);

    /** Organisations with an active funding commitment for the project. */
    Set<UUID> funders(UUID projectId);

    /** OrganisationChanged: type and vetting status. */
    void saveOrganisation(UUID organisationId, String type, String status);

    /** RewardCommitted (active) and RewardCommitmentWithdrawn (inactive). */
    void saveFunding(UUID commitmentId, UUID projectId, UUID rewardOfferId, UUID funderOrganisationId,
                     boolean active);

    /** RewardCommitmentWithdrawn carries no funder: the stored commitment is marked inactive. */
    void withdrawFunding(UUID commitmentId);
}
