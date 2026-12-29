package org.ngplatform.reward.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import org.ngplatform.reward.api.generated.model.RewardPage;
import org.ngplatform.reward.api.generated.model.RewardState;
import org.ngplatform.reward.api.generated.resources.MeResource;
import org.ngplatform.reward.application.RewardService;

/** /api/v1/me/rewards: signed in. */
public class MeResourceImpl implements MeResource {

    @Inject
    RewardService rewards;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;

    @Override
    @Authenticated
    public RewardPage listMyRewards(RewardState state, String cursor, Integer limit, String acceptLanguage) {
        var s = state == null ? null : org.ngplatform.reward.domain.RewardState.valueOf(state.value());
        return mapper.rewards(rewards.mine(callers.required(), s, cursor, limit));
    }
}
