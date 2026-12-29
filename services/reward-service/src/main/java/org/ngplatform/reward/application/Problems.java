package org.ngplatform.reward.application;

import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.PlatformException;
import org.ngplatform.reward.domain.RewardErrors;

/** Not-found errors the use cases share. */
final class Problems {

    private Problems() {
    }

    static PlatformException commitmentNotFound() {
        return Errors.notFound(RewardErrors.COMMITMENT_NOT_FOUND, "No funding commitment or code pool with this ID");
    }

    static PlatformException rewardNotFound() {
        return Errors.notFound(RewardErrors.REWARD_NOT_FOUND, "No reward with this ID for the caller");
    }
}
