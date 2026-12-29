package org.ngplatform.reward.application;

import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.reward.application.Views.RevealedCode;
import org.ngplatform.reward.application.events.RewardEvents;
import org.ngplatform.reward.application.port.Caller;
import org.ngplatform.reward.application.port.CodeCipher;
import org.ngplatform.reward.application.port.Cursors;
import org.ngplatform.reward.application.port.Funding;
import org.ngplatform.reward.application.port.Page;
import org.ngplatform.reward.application.port.Rewards;
import org.ngplatform.reward.domain.CodePool;
import org.ngplatform.reward.domain.FundingCommitment;
import org.ngplatform.reward.domain.FundingMethod;
import org.ngplatform.reward.domain.ProblemReason;
import org.ngplatform.reward.domain.Reward;
import org.ngplatform.reward.domain.RewardCode;
import org.ngplatform.reward.domain.RewardErrors;
import org.ngplatform.reward.domain.RewardState;
import org.ngplatform.reward.domain.Transition;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * What a contributor does with their rewards, and the funder's delivery report (LLD 23.6). Reward state is never
 * cached: correctness over speed.
 */
@ApplicationScoped
public class RewardService {

    private static final Logger LOG = Logger.getLogger(RewardService.class);
    /** States in which the assigned code can still be shown. */
    private static final Set<RewardState> CODE_VISIBLE = Set.of(RewardState.DELIVERED, RewardState.FULFILLED);

    private final Rewards rewards;
    private final Funding funding;
    private final CodeCipher cipher;
    private final Fulfilment fulfilment;
    private final Outbox outbox;

    @Inject
    public RewardService(Rewards rewards, Funding funding, CodeCipher cipher, Fulfilment fulfilment,
                         @PlatformModule("reward") Outbox outbox) {
        this.rewards = rewards;
        this.funding = funding;
        this.cipher = cipher;
        this.fulfilment = fulfilment;
        this.outbox = outbox;
    }

    @Transactional
    public Page<Reward> mine(Caller caller, RewardState state, String cursor, Integer limit) {
        int n = Cursors.limit(limit);
        return Cursors.page(rewards.ofContributor(caller.personId(), state, Cursors.decode(cursor), n + 1), n,
                Reward::id);
    }

    @Transactional
    public Reward get(UUID rewardId, Caller caller) {
        return own(rewards.find(rewardId), caller);
    }

    /**
     * POST /rewards/{id}/claim (step-up): shows the assigned code. An EARNED reward whose pool had no code tries
     * again; if the pool is still empty the funder has been told (RewardCodePoolLow) and the call fails with
     * POOL_EXHAUSTED after that event is committed.
     */
    public RevealedCode claim(UUID rewardId, Caller caller) {
        Optional<RevealedCode> code = QuarkusTransaction.joiningExisting().call(() -> reveal(rewardId, caller));
        return code.orElseThrow(() -> Errors.conflict(RewardErrors.POOL_EXHAUSTED,
                "No usable code is left in the pool; the funder has been asked to top it up"));
    }

    private Optional<RevealedCode> reveal(UUID rewardId, Caller caller) {
        Reward r = own(rewards.lock(rewardId), caller);
        r.requireNotHeld();
        FundingCommitment c = funding.commitment(r.commitmentId()).orElseThrow();
        if (c.method() != FundingMethod.CODE_POOL) {
            throw Errors.conflict(RewardErrors.INVALID_REWARD_STATE, "The funder delivers this reward directly");
        }
        if (r.state() == RewardState.EARNED && !fulfilment.tryAssignCode(r, c)) {
            return Optional.empty();
        }
        if (!CODE_VISIBLE.contains(r.state())) {
            throw Errors.conflict(RewardErrors.INVALID_REWARD_STATE,
                    "No code can be shown for a reward in state " + r.state());
        }
        RewardCode code = funding.assignedTo(r.id()).orElseThrow();
        CodePool pool = funding.pool(code.poolId()).orElseThrow();
        String value = cipher.decrypt(code.id(), code.value());
        r.revealed(fulfilment.now());
        rewards.update(r);
        LOG.infof("Reward %s: code shown to its contributor", r.id());
        return Optional.of(new RevealedCode(r.id(), value, code.valueHint(), code.expiresAt(), pool.description()));
    }

    /** POST /rewards/{id}/confirm: DELIVERED -> FULFILLED. */
    @Transactional
    public Reward confirm(UUID rewardId, Caller caller) {
        Reward r = own(rewards.lock(rewardId), caller);
        Transition t = r.fulfil(fulfilment.now());
        fulfilment.record(r, Optional.of(t), caller.personId(), null);
        return rewards.find(rewardId).orElseThrow();
    }

    /** POST /rewards/{id}/problems: DELIVERED -> PROBLEM; trust-safety opens a case from the event. */
    @Transactional
    public Reward reportProblem(UUID rewardId, Caller caller, ProblemReason reason) {
        Reward r = own(rewards.lock(rewardId), caller);
        Transition t = r.reportProblem();
        fulfilment.record(r, Optional.of(t), caller.personId(), reason.name());
        FundingCommitment c = funding.commitment(r.commitmentId()).orElseThrow();
        outbox.publish(RewardEvents.PROBLEM_REPORTED, r.id(), new RewardEvents.RewardProblemReported(r.id(),
                r.contributorId(), c.funderOrganisationId(), reason.name()));
        return rewards.find(rewardId).orElseThrow();
    }

    /** POST /rewards/{id}/delivered: the funder's owners and members, FUNDER_DELIVERS only. */
    @Transactional
    public Reward reportDelivery(UUID rewardId, Caller caller, OffsetDateTime deliveredAt) {
        Reward r = rewards.lock(rewardId).filter(x -> !x.isAllocation()).orElseThrow(Problems::rewardNotFound);
        FundingCommitment c = funding.commitment(r.commitmentId()).orElseThrow();
        caller.requireOrgRole(c.funderOrganisationId(), FundingService.OWNER, FundingService.MEMBER);
        if (c.method() != FundingMethod.FUNDER_DELIVERS) {
            throw Errors.conflict(RewardErrors.INVALID_REWARD_STATE, "This reward is delivered as a code");
        }
        OffsetDateTime now = fulfilment.now();
        OffsetDateTime at = deliveredAt == null || deliveredAt.isAfter(now) ? now : deliveredAt;
        Transition t = r.deliver(at);
        fulfilment.record(r, Optional.of(t), caller.personId(), null);
        return rewards.find(rewardId).orElseThrow();
    }

    /** The caller's own reward for a contribution; REWARD_NOT_FOUND for anyone else's. */
    private static Reward own(Optional<Reward> reward, Caller caller) {
        UUID person = caller.personId();
        return reward.filter(r -> !r.isAllocation() && r.contributorId().equals(person))
                .orElseThrow(Problems::rewardNotFound);
    }
}
