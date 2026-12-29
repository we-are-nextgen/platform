package org.ngplatform.reward.domain;

import org.ngplatform.platform.errors.Errors;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * A contributor's reward and its state machine (LLD 23.6). Each change returns the {@link Transition} it made, or
 * empty when the reward stays in its state, so callers record history and publish only real changes.
 */
public class Reward {

    private final UUID id;
    private final UUID contributorId;
    private final UUID contributionId;
    private final UUID allocationId;
    private final UUID projectId;
    private final UUID commitmentId;
    private final RewardType type;
    private final FundingMethod method;
    private final OffsetDateTime createdAt;
    private final EnumSet<HoldReason> holds;
    private RewardState state;
    private LocalDate dueOn;
    private OffsetDateTime deliveredAt;
    private OffsetDateTime revealedAt;
    private OffsetDateTime fulfilledAt;
    private UUID problemCaseId;
    private long version;

    public Reward(UUID id, UUID contributorId, UUID contributionId, UUID allocationId, UUID projectId,
                  UUID commitmentId, RewardType type, FundingMethod method, RewardState state, Set<HoldReason> holds,
                  LocalDate dueOn, OffsetDateTime deliveredAt, OffsetDateTime revealedAt, OffsetDateTime fulfilledAt,
                  UUID problemCaseId, long version, OffsetDateTime createdAt) {
        this.id = Objects.requireNonNull(id);
        this.contributorId = Objects.requireNonNull(contributorId);
        this.contributionId = contributionId;
        this.allocationId = allocationId;
        this.projectId = Objects.requireNonNull(projectId);
        this.commitmentId = Objects.requireNonNull(commitmentId);
        this.type = Objects.requireNonNull(type);
        this.method = Objects.requireNonNull(method);
        this.state = Objects.requireNonNull(state);
        this.holds = holds == null || holds.isEmpty() ? EnumSet.noneOf(HoldReason.class) : EnumSet.copyOf(holds);
        this.dueOn = dueOn;
        this.deliveredAt = deliveredAt;
        this.revealedAt = revealedAt;
        this.fulfilledAt = fulfilledAt;
        this.problemCaseId = problemCaseId;
        this.version = version;
        this.createdAt = createdAt;
    }

    /** — -> EARNED: an attested contribution covered by a commitment with quantity left. */
    public static Reward earn(UUID id, UUID contributorId, UUID contributionId, FundingCommitment commitment,
                              OffsetDateTime now) {
        return new Reward(id, contributorId, contributionId, null, commitment.projectId(), commitment.id(),
                commitment.type(), commitment.method(), RewardState.EARNED, Set.of(), null, null, null, null, null,
                0, now);
    }

    /** A code allocated to a bootcamp seat (internal allocations): no contribution, delivered at once. */
    public static Reward allocated(UUID id, UUID personId, UUID allocationId, FundingCommitment commitment,
                                   OffsetDateTime now) {
        return new Reward(id, personId, null, allocationId, commitment.projectId(), commitment.id(),
                commitment.type(), FundingMethod.CODE_POOL, RewardState.EARNED, Set.of(), null, null, null, null,
                null, 0, now);
    }

    /** EARNED -> HELD, or one more reason on a held reward. Rewards past EARNED are not held any more. */
    public Optional<Transition> hold(HoldReason reason) {
        if (state != RewardState.EARNED && state != RewardState.HELD) {
            return Optional.empty();
        }
        holds.add(reason);
        return move(RewardState.HELD);
    }

    /** One hold reason ends; the last one takes HELD back to EARNED. */
    public Optional<Transition> endHold(HoldReason reason) {
        holds.remove(reason);
        if (state == RewardState.HELD && holds.isEmpty()) {
            return move(RewardState.EARNED);
        }
        return Optional.empty();
    }

    /** EARNED or PROBLEM -> DELIVERED: a code is assigned, or the funder reports delivery. */
    public Transition deliver(OffsetDateTime at) {
        requireNotHeld();
        require(state == RewardState.EARNED || state == RewardState.PROBLEM, "deliver");
        deliveredAt = at;
        return move(RewardState.DELIVERED).orElseThrow();
    }

    /** The contributor has seen the code (claim, step-up); the first time is kept. */
    public void revealed(OffsetDateTime at) {
        if (revealedAt == null) {
            revealedAt = at;
        }
    }

    /** DELIVERED -> FULFILLED: the contributor confirms, or the fulfilment period passes without a problem. */
    public Transition fulfil(OffsetDateTime at) {
        require(state == RewardState.DELIVERED, "confirm");
        fulfilledAt = at;
        return move(RewardState.FULFILLED).orElseThrow();
    }

    /** DELIVERED -> PROBLEM: the contributor reports that the reward does not work or did not arrive. */
    public Transition reportProblem() {
        require(state == RewardState.DELIVERED, "report a problem with");
        return move(RewardState.PROBLEM).orElseThrow();
    }

    /** EARNED or HELD -> WITHDRAWN; a reward already delivered stays owed. */
    public Optional<Transition> withdraw() {
        if (state != RewardState.EARNED && state != RewardState.HELD) {
            return Optional.empty();
        }
        holds.clear();
        return move(RewardState.WITHDRAWN);
    }

    /** DELIVERED -> EXPIRED: the code expired unclaimed and no replacement was asked for in time. */
    public Transition expire() {
        require(state == RewardState.DELIVERED, "expire");
        return move(RewardState.EXPIRED).orElseThrow();
    }

    public void problemCase(UUID caseId) {
        problemCaseId = caseId;
    }

    public void requireNotHeld() {
        if (state == RewardState.HELD) {
            throw Errors.conflict(RewardErrors.REWARD_HELD,
                    "The reward is held until an identity check passes or a dispute closes");
        }
    }

    private void require(boolean allowed, String action) {
        requireNotHeld();
        if (!allowed) {
            throw Errors.conflict(RewardErrors.INVALID_REWARD_STATE,
                    "Cannot %s a reward in state %s".formatted(action, state));
        }
    }

    private Optional<Transition> move(RewardState to) {
        if (state == to) {
            return Optional.empty();
        }
        Transition t = new Transition(state, to);
        state = to;
        return Optional.of(t);
    }

    public boolean isAllocation() {
        return contributionId == null;
    }

    public UUID id() { return id; }
    public UUID contributorId() { return contributorId; }
    public UUID contributionId() { return contributionId; }
    public UUID allocationId() { return allocationId; }
    public UUID projectId() { return projectId; }
    public UUID commitmentId() { return commitmentId; }
    public RewardType type() { return type; }
    public FundingMethod method() { return method; }
    public RewardState state() { return state; }
    public Set<HoldReason> holds() { return holds.isEmpty() ? Set.of() : EnumSet.copyOf(holds); }
    public LocalDate dueOn() { return dueOn; }
    public OffsetDateTime deliveredAt() { return deliveredAt; }
    public OffsetDateTime revealedAt() { return revealedAt; }
    public OffsetDateTime fulfilledAt() { return fulfilledAt; }
    public UUID problemCaseId() { return problemCaseId; }
    public long version() { return version; }
    public OffsetDateTime createdAt() { return createdAt; }
}
