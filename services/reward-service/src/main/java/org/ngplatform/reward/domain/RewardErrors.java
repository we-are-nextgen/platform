package org.ngplatform.reward.domain;

/** Service error codes of contracts/errors.yaml (LLD 23.6). */
public final class RewardErrors {

    public static final String REWARD_NOT_FOUND = "REWARD_NOT_FOUND";
    public static final String COMMITMENT_NOT_FOUND = "COMMITMENT_NOT_FOUND";
    public static final String INVALID_REWARD_STATE = "INVALID_REWARD_STATE";
    public static final String REWARD_HELD = "REWARD_HELD";
    public static final String POOL_INSUFFICIENT = "POOL_INSUFFICIENT";
    public static final String POOL_EXHAUSTED = "POOL_EXHAUSTED";
    public static final String CODE_EXPIRES_TOO_SOON = "CODE_EXPIRES_TOO_SOON";
    public static final String COMMITMENT_LOCKED = "COMMITMENT_LOCKED";
    public static final String FUNDER_NOT_VETTED = "FUNDER_NOT_VETTED";

    private RewardErrors() {
    }
}
