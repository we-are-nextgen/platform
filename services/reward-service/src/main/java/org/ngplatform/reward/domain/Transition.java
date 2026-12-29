package org.ngplatform.reward.domain;

/** A reward state change, kept in the reward's history. */
public record Transition(RewardState from, RewardState to) {
}
