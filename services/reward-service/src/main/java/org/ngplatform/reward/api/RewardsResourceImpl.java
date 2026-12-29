package org.ngplatform.reward.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.platform.security.RequiresAuthLevel;
import org.ngplatform.reward.api.generated.model.ClaimedReward;
import org.ngplatform.reward.api.generated.model.DeliveryReport;
import org.ngplatform.reward.api.generated.model.ProblemReport;
import org.ngplatform.reward.api.generated.model.Reward;
import org.ngplatform.reward.api.generated.resources.RewardsResource;
import org.ngplatform.reward.application.RewardService;
import org.ngplatform.reward.domain.ProblemReason;

import java.util.UUID;

/** /api/v1/rewards/{rewardId}/**: the reward's contributor; the funder's members report delivery. */
public class RewardsResourceImpl implements RewardsResource {

    @Inject
    RewardService rewards;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;
    @Inject
    ResponseMeta meta;

    @Override
    @Authenticated
    @RequiresAuthLevel
    public ClaimedReward claimReward(UUID rewardId, String acceptLanguage) {
        meta.noStore();
        return mapper.claimed(rewards.claim(rewardId, callers.required()));
    }

    @Override
    @Authenticated
    public Reward confirmReward(UUID rewardId, String acceptLanguage) {
        return mapper.reward(rewards.confirm(rewardId, callers.required()));
    }

    @Override
    @Authenticated
    public Reward getReward(UUID rewardId, String acceptLanguage) {
        var r = rewards.get(rewardId, callers.required());
        meta.etag(r.version());
        return mapper.reward(r);
    }

    @Override
    @Authenticated
    public Reward reportDelivery(UUID rewardId, DeliveryReport report, String acceptLanguage) {
        return mapper.reward(rewards.reportDelivery(rewardId, callers.required(), report.getDeliveredAt()));
    }

    @Override
    @Authenticated
    public Reward reportRewardProblem(UUID rewardId, ProblemReport report, String acceptLanguage) {
        return mapper.reward(rewards.reportProblem(rewardId, callers.required(),
                ProblemReason.valueOf(report.getReason().value())));
    }
}
