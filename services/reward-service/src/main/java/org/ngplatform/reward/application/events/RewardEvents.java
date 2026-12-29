package org.ngplatform.reward.application.events;

import java.util.List;
import java.util.UUID;

/** Event data of contracts/asyncapi.yaml; published through the outbox (LLD 6). */
public final class RewardEvents {

    public static final String COMMITTED = "RewardCommitted";
    public static final String COMMITMENT_WITHDRAWN = "RewardCommitmentWithdrawn";
    public static final String EARNED = "RewardEarned";
    public static final String HELD = "RewardHeld";
    public static final String RELEASED = "RewardReleased";
    public static final String DELIVERED = "RewardDelivered";
    public static final String FULFILLED = "RewardFulfilled";
    public static final String PROBLEM_REPORTED = "RewardProblemReported";
    public static final String WITHDRAWN = "RewardWithdrawn";
    public static final String CODE_POOL_LOW = "RewardCodePoolLow";

    private RewardEvents() {
    }

    public record RewardCommitted(UUID commitmentId, UUID projectId, UUID rewardOfferId, UUID funderOrganisationId,
                                  int quantity) {
    }

    public record RewardCommitmentWithdrawn(UUID commitmentId, UUID projectId, UUID rewardOfferId) {
    }

    public record RewardEarned(UUID rewardId, UUID contributorId, UUID contributionId, UUID projectId, String type) {
    }

    public record RewardHeld(UUID rewardId, UUID contributorId, List<String> reasons) {
    }

    public record RewardReleased(UUID rewardId, UUID contributorId) {
    }

    public record RewardDelivered(UUID rewardId, UUID contributorId, UUID contributionId, String type,
                                  String method) {
    }

    public record RewardFulfilled(UUID rewardId, UUID contributorId, boolean confirmed) {
    }

    public record RewardProblemReported(UUID rewardId, UUID contributorId, UUID funderOrganisationId,
                                        String reason) {
    }

    public record RewardWithdrawn(UUID rewardId, UUID contributorId, String reason) {
    }

    public record RewardCodePoolLow(UUID poolId, UUID commitmentId, UUID funderOrganisationId, UUID projectId,
                                    int available, int openDemand) {
    }
}
