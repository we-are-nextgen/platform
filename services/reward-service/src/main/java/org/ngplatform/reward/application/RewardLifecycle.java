package org.ngplatform.reward.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.reward.application.events.RewardEvents;
import org.ngplatform.reward.application.port.Funding;
import org.ngplatform.reward.application.port.Projects;
import org.ngplatform.reward.application.port.Rewards;
import org.ngplatform.reward.domain.FundingCommitment;
import org.ngplatform.reward.domain.FundingMethod;
import org.ngplatform.reward.domain.HoldReason;
import org.ngplatform.reward.domain.Reward;
import org.ngplatform.reward.domain.RewardCode;
import org.ngplatform.reward.domain.RewardOffer;
import org.ngplatform.reward.domain.RewardState;
import org.ngplatform.reward.domain.WithdrawReason;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Rewards driven by other services' events and by time (LLD 23.6). Each handler runs in the inbox's transaction, so
 * a repeated event changes nothing. Decided on #45: rewards stay HELD until IdentityCheckPassed, also while
 * trust-safety-service is not built; nothing is lost.
 */
@ApplicationScoped
public class RewardLifecycle {

    private static final Logger LOG = Logger.getLogger(RewardLifecycle.class);
    /** Contribution states after a dispute in which the reward is no longer owed. */
    private static final Set<String> NOT_VERIFIED = Set.of("REJECTED", "WITHDRAWN");
    /** Case outcomes that close a reward problem without a replacement. */
    private static final Set<String> NO_REPLACEMENT = Set.of("DISMISSED", "REJECTED", "NO_ACTION");

    private final Funding funding;
    private final Rewards rewards;
    private final Projects projects;
    private final Fulfilment fulfilment;
    private final FundingService fundingService;
    private final Outbox outbox;
    private final RewardConfig config;

    @Inject
    public RewardLifecycle(Funding funding, Rewards rewards, Projects projects, Fulfilment fulfilment,
                           FundingService fundingService, @PlatformModule("reward") Outbox outbox,
                           RewardConfig config) {
        this.funding = funding;
        this.rewards = rewards;
        this.projects = projects;
        this.fulfilment = fulfilment;
        this.fundingService = fundingService;
        this.outbox = outbox;
        this.config = config;
    }

    /**
     * ContributionAttested: — -> EARNED at level reward.min-level or higher, if a COMMITTED commitment with quantity
     * left covers the contribution (#45: the milestone's offer first, then the whole project's, oldest first; one
     * reward per contribution). Without a passed identity check the reward is HELD at once.
     */
    public void attested(UUID contributionId, UUID contributorId, UUID projectId, UUID milestoneId, int level) {
        if (level < config.minLevel() || rewards.lockByContribution(contributionId).isPresent()) {
            return;
        }
        Optional<FundingCommitment> cover = funding.lockCoveringCandidates(projectId, milestoneId).stream()
                .filter(c -> funding.rewardsOn(c.id()) < c.quantity()).findFirst();
        if (cover.isEmpty()) {
            LOG.infof("Contribution %s: no commitment with quantity left covers it, so no reward", contributionId);
            return;
        }
        FundingCommitment c = cover.get();
        Reward r = Reward.earn(Ids.newId(), contributorId, contributionId, c, fulfilment.now());
        rewards.insert(r);
        rewards.history(r.id(), null, RewardState.EARNED.name(), null, null, fulfilment.now());
        outbox.publish(RewardEvents.EARNED, r.id(), new RewardEvents.RewardEarned(r.id(), contributorId,
                contributionId, projectId, r.type().name()));
        if (!rewards.identityPassed(contributorId)) {
            fulfilment.record(r, r.hold(HoldReason.IDENTITY), null, HoldReason.IDENTITY.name());
            return;
        }
        fulfilment.release(r);
    }

    /** ContributionRejected or ContributionWithdrawn: EARNED or HELD -> WITHDRAWN. */
    public void noLongerVerified(UUID contributionId, WithdrawReason reason) {
        rewards.lockByContribution(contributionId).ifPresent(r ->
                fulfilment.record(r, r.withdraw(), null, reason.name()));
    }

    /** ContributionDisputed: the reward is held until the dispute closes. */
    public void disputed(UUID contributionId) {
        rewards.lockByContribution(contributionId).ifPresent(r ->
                fulfilment.record(r, r.hold(HoldReason.DISPUTE), null, HoldReason.DISPUTE.name()));
    }

    /** ContributionDisputeResolved: withdrawn when the contribution ends rejected or withdrawn; otherwise released. */
    public void disputeResolved(UUID contributionId, String contributionStatus) {
        rewards.lockByContribution(contributionId).ifPresent(r -> {
            if (NOT_VERIFIED.contains(contributionStatus)) {
                fulfilment.record(r, r.withdraw(), null, WithdrawReason.DISPUTE_UPHELD.name());
                return;
            }
            fulfilment.record(r, r.endHold(HoldReason.DISPUTE), null, null);
            fulfilment.release(r);
        });
    }

    /** IdentityCheckPassed: the person's identity holds end; rewards without another hold are released. */
    public void identityPassed(UUID personId, OffsetDateTime at) {
        rewards.identity(personId, true, at);
        for (Reward r : rewards.lockOpenOf(personId)) {
            fulfilment.record(r, r.endHold(HoldReason.IDENTITY), null, null);
            fulfilment.release(r);
        }
    }

    /** IdentityCheckFailed: rewards stay held; trust-safety-service opens a case. */
    public void identityFailed(UUID personId, OffsetDateTime at) {
        rewards.identity(personId, false, at);
    }

    /**
     * CaseResolved for a reward problem: a CODE_POOL reward gets a replacement code and its old code is revoked; a
     * FUNDER_DELIVERS reward waits for the funder to deliver again. Outcomes DISMISSED, REJECTED and NO_ACTION keep
     * the code the reward has.
     */
    public void caseResolved(UUID caseId, String kind, String subjectType, UUID subjectId, String outcome) {
        if (!"REWARD_PROBLEM".equals(kind) || !"REWARD".equalsIgnoreCase(subjectType)) {
            return;
        }
        rewards.lock(subjectId).filter(r -> r.state() == RewardState.PROBLEM).ifPresent(r -> {
            r.problemCase(caseId);
            if (NO_REPLACEMENT.contains(outcome)) {
                fulfilment.record(r, Optional.of(r.deliver(r.deliveredAt() == null ? fulfilment.now()
                        : r.deliveredAt())), null, "CASE_" + outcome);
                return;
            }
            rewards.update(r);
            if (r.method() != FundingMethod.CODE_POOL) {
                return;
            }
            Optional<RewardCode> old = funding.assignedTo(r.id());
            old.ifPresent(code -> funding.revokeCode(code.id()));
            FundingCommitment c = funding.commitment(r.commitmentId()).orElseThrow();
            if (!fulfilment.tryAssignCode(r, c)) {
                LOG.infof("Reward %s: no replacement code yet", r.id());
            }
        });
    }

    public void projectStateChanged(UUID projectId, UUID organisationId, String to, OffsetDateTime at) {
        projects.state(projectId, organisationId, to, at);
    }

    public void offerAdded(RewardOffer offer) {
        projects.offerAdded(offer);
    }

    public void offerRemoved(UUID offerId) {
        projects.offerRemoved(offerId);
        fundingService.offerRemoved(offerId);
    }

    public void memberAdded(UUID projectId, UUID personId, String role) {
        projects.memberAdded(projectId, personId, role);
    }

    public void memberRemoved(UUID projectId, UUID personId) {
        projects.memberRemoved(projectId, personId);
    }

    /**
     * PersonErased: the person's rewards keep counting against commitments under a pseudonym, so funders' figures
     * stay right; identity status and project memberships are deleted.
     */
    public void personErased(UUID personId, UUID pseudonym) {
        rewards.erase(personId, pseudonym);
        projects.erase(personId);
    }

    /** Job: DELIVERED -> FULFILLED when reward.fulfil-after passed without a problem report. */
    @Transactional
    public int fulfilDue() {
        List<UUID> due = rewards.fulfilmentDue(fulfilment.now().minus(config.fulfilAfter()), config.jobs().batch());
        for (UUID id : due) {
            rewards.lock(id).filter(r -> r.state() == RewardState.DELIVERED).ifPresent(r ->
                    fulfilment.record(r, Optional.of(r.fulfil(fulfilment.now())), null, Fulfilment.PERIOD_ENDED));
        }
        return due.size();
    }

    /** Job: DELIVERED -> EXPIRED when the code was never shown and expired reward.expire-after ago. */
    @Transactional
    public int expireUnclaimed() {
        List<UUID> due = rewards.unclaimedExpired(fulfilment.now().minus(config.expireAfter()),
                config.jobs().batch());
        for (UUID id : due) {
            rewards.lock(id).filter(r -> r.state() == RewardState.DELIVERED).ifPresent(r ->
                    fulfilment.record(r, Optional.of(r.expire()), null, "CODE_EXPIRED_UNCLAIMED"));
        }
        return due.size();
    }
}
