package org.ngplatform.reward.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.FieldError;
import org.ngplatform.platform.errors.SharedErrorCodes;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.platform.security.PersonContext.OrganisationAccess;
import org.ngplatform.reward.application.Views.AllocationView;
import org.ngplatform.reward.application.Views.CodeInput;
import org.ngplatform.reward.application.Views.PoolView;
import org.ngplatform.reward.application.Views.Rejection;
import org.ngplatform.reward.application.Views.UploadResult;
import org.ngplatform.reward.application.events.RewardEvents;
import org.ngplatform.reward.application.port.Caller;
import org.ngplatform.reward.application.port.CodeCipher;
import org.ngplatform.reward.application.port.Cursors;
import org.ngplatform.reward.application.port.Funding;
import org.ngplatform.reward.application.port.IdempotencyStore;
import org.ngplatform.reward.application.port.Page;
import org.ngplatform.reward.application.port.PoolCountsCache;
import org.ngplatform.reward.application.port.Projects;
import org.ngplatform.reward.application.port.Rewards;
import org.ngplatform.reward.domain.CodePool;
import org.ngplatform.reward.domain.CodeState;
import org.ngplatform.reward.domain.CommitmentStatus;
import org.ngplatform.reward.domain.FundingCommitment;
import org.ngplatform.reward.domain.FundingMethod;
import org.ngplatform.reward.domain.Reward;
import org.ngplatform.reward.domain.RewardCode;
import org.ngplatform.reward.domain.RewardErrors;
import org.ngplatform.reward.domain.RewardOffer;
import org.ngplatform.reward.domain.Transition;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Funding commitments and code pools (LLD 23.6), changed by the funder's organisation owner. Decided on #45: the
 * commitment's quantity equals the offer's (one funder per offer), and the project owner and the funder's members may
 * list a project's commitments.
 */
@ApplicationScoped
public class FundingService {

    static final String COMMIT_OPERATION = "createFundingCommitment";
    static final String ALLOCATE_OPERATION = "allocateCodes";
    /** Project states in which commitments may still change: funded before open. */
    static final Set<String> FUNDING_OPEN = Set.of("DRAFT", "IN_REVIEW");
    static final String OWNER = "OWNER";
    static final String MEMBER = "MEMBER";

    private final Funding funding;
    private final Rewards rewards;
    private final Projects projects;
    private final CodeCipher cipher;
    private final IdempotencyStore idempotency;
    private final Fulfilment fulfilment;
    private final PoolCountsReader poolCounts;
    private final PoolCountsCache poolCache;
    private final Outbox outbox;
    private final RewardConfig config;

    @Inject
    public FundingService(Funding funding, Rewards rewards, Projects projects, CodeCipher cipher,
                          IdempotencyStore idempotency, Fulfilment fulfilment, PoolCountsReader poolCounts,
                          PoolCountsCache poolCache, @PlatformModule("reward") Outbox outbox, RewardConfig config) {
        this.funding = funding;
        this.rewards = rewards;
        this.projects = projects;
        this.cipher = cipher;
        this.idempotency = idempotency;
        this.fulfilment = fulfilment;
        this.poolCounts = poolCounts;
        this.poolCache = poolCache;
        this.outbox = outbox;
        this.config = config;
    }

    /** POST /projects/{projectId}/funding-commitments: org role OWNER of the funder; funder VETTED. */
    @Transactional
    public FundingCommitment create(UUID projectId, Caller caller, UUID idempotencyKey, UUID offerId,
                                    UUID funderOrganisationId, FundingMethod method, int quantity) {
        Optional<UUID> earlier = idempotency.find(idempotencyKey, COMMIT_OPERATION, caller.subject());
        if (earlier.isPresent()) {
            return funding.commitment(earlier.get()).orElseThrow();
        }
        caller.requireOrgRole(funderOrganisationId, OWNER);
        if (!caller.organisation(funderOrganisationId).map(OrganisationAccess::vetted).orElse(false)) {
            throw Errors.conflict(RewardErrors.FUNDER_NOT_VETTED, "The funding organisation is not vetted yet");
        }
        RewardOffer offer = projects.offer(offerId).filter(o -> !o.removed())
                .orElseThrow(() -> invalid("rewardOfferId", "UNKNOWN_OFFER", "No reward offer with this ID"));
        List<FieldError> errors = new ArrayList<>();
        if (!offer.projectId().equals(projectId)) {
            errors.add(new FieldError("rewardOfferId", "NOT_IN_PROJECT", "The offer belongs to another project"));
        }
        if (!offer.funderOrganisationId().equals(funderOrganisationId)) {
            errors.add(new FieldError("funderOrganisationId", "NOT_OFFER_FUNDER",
                    "The offer names another funder"));
        }
        if (quantity != offer.quantity()) {
            errors.add(new FieldError("quantity", "MUST_EQUAL_OFFER",
                    "The quantity must equal the offer's: " + offer.quantity()));
        }
        if (!errors.isEmpty()) {
            throw Errors.validation(errors);
        }
        requireFundingOpen(projectId);
        if (funding.liveCommitmentForOffer(offerId).isPresent()) {
            throw Errors.conflict(RewardErrors.COMMITMENT_LOCKED, "The offer already has a commitment");
        }
        OffsetDateTime now = fulfilment.now();
        UUID poolId = method == FundingMethod.CODE_POOL ? Ids.newId() : null;
        FundingCommitment c = FundingCommitment.open(Ids.newId(), offer, method, poolId, now);
        funding.insert(c);
        if (poolId != null) {
            funding.insertPool(new CodePool(poolId, c.id(), c.funderOrganisationId(), c.type(), null,
                    config.minimumUsableDays(), null, now));
        }
        idempotency.remember(idempotencyKey, COMMIT_OPERATION, caller.subject(), c.id());
        return c;
    }

    /** GET /projects/{projectId}/funding-commitments: the project owner sees all; a funder's members their own. */
    @Transactional
    public Page<FundingCommitment> list(UUID projectId, Caller caller, String cursor, Integer limit) {
        UUID person = caller.personId();
        int n = Cursors.limit(limit);
        Set<UUID> funders = projects.isOwner(projectId, person) ? null : caller.organisationsWith(OWNER, MEMBER);
        if (funders != null && funders.isEmpty()) {
            throw Errors.forbidden(SharedErrorCodes.FORBIDDEN, "Project owner or funder member required");
        }
        List<FundingCommitment> rows = funding.commitmentsOfProject(projectId, funders, Cursors.decode(cursor),
                n + 1);
        if (funders != null && rows.isEmpty() && cursor == null) {
            throw Errors.forbidden(SharedErrorCodes.FORBIDDEN, "Project owner or funder member required");
        }
        return Cursors.page(rows, n, FundingCommitment::id);
    }

    /** POST /funding-commitments/{id}/accept-obligation: OWNER of the funder, step-up; FUNDER_DELIVERS only. */
    @Transactional
    public FundingCommitment acceptObligation(UUID commitmentId, Caller caller) {
        FundingCommitment c = lockedCommitment(commitmentId);
        caller.requireOrgRole(c.funderOrganisationId(), OWNER);
        c.acceptObligation(caller.personId(), fulfilment.now());
        funding.update(c);
        publishCommitted(c);
        return funding.commitment(commitmentId).orElseThrow();
    }

    /** POST /funding-commitments/{id}/withdraw: OWNER of the funder, only while the project is not open. */
    @Transactional
    public FundingCommitment withdraw(UUID commitmentId, Caller caller) {
        FundingCommitment c = lockedCommitment(commitmentId);
        caller.requireOrgRole(c.funderOrganisationId(), OWNER);
        if (c.status() == CommitmentStatus.WITHDRAWN) {
            return c;
        }
        requireFundingOpen(c.projectId());
        if (funding.rewardsOn(c.id()) > 0) {
            throw Errors.conflict(RewardErrors.COMMITMENT_LOCKED, "Rewards were earned on this commitment");
        }
        withdrawCommitment(c);
        return funding.commitment(commitmentId).orElseThrow();
    }

    /** POST /code-pools/{poolId}/codes: OWNER of the funder, step-up; up to reward.upload.max-codes per call. */
    @Transactional
    public UploadResult upload(UUID poolId, Caller caller, List<CodeInput> codes) {
        CodePool pool = funding.pool(poolId).orElseThrow(Problems::commitmentNotFound);
        FundingCommitment c = lockedCommitment(pool.commitmentId());
        caller.requireOrgRole(c.funderOrganisationId(), OWNER);
        if (c.status() == CommitmentStatus.WITHDRAWN) {
            throw Errors.conflict(RewardErrors.COMMITMENT_LOCKED, "The commitment was withdrawn");
        }
        if (codes.isEmpty() || codes.size() > config.upload().maxCodes()) {
            throw invalid("codes", "COUNT", "Upload 1 to %d codes per call".formatted(config.upload().maxCodes()));
        }
        OffsetDateTime now = fulfilment.now();
        OffsetDateTime minExpiry = pool.minimumExpiry(now);
        List<Rejection> rejected = new ArrayList<>();
        int accepted = 0;
        for (int i = 0; i < codes.size(); i++) {
            CodeInput in = codes.get(i);
            String value = in.value() == null ? "" : in.value().strip();
            if (value.isEmpty() || value.length() > 500) {
                rejected.add(new Rejection(i, "VALUE_INVALID"));
            } else if (in.expiresAt() == null) {
                rejected.add(new Rejection(i, "EXPIRY_MISSING"));
            } else if (!in.expiresAt().isAfter(minExpiry)) {
                rejected.add(new Rejection(i, RewardErrors.CODE_EXPIRES_TOO_SOON));
            } else if (in.valueHint() != null && in.valueHint().length() > 80) {
                rejected.add(new Rejection(i, "HINT_TOO_LONG"));
            } else {
                UUID id = Ids.newId();
                RewardCode code = new RewardCode(id, poolId, cipher.encrypt(id, poolId, value), in.valueHint(),
                        in.expiresAt(), CodeState.AVAILABLE, null, now);
                if (funding.insertCode(code)) {
                    accepted++;
                } else {
                    rejected.add(new Rejection(i, "DUPLICATE"));
                }
            }
        }
        if (accepted == 0 && rejected.stream().allMatch(r -> r.code().equals(RewardErrors.CODE_EXPIRES_TOO_SOON))) {
            throw Errors.conflict(RewardErrors.CODE_EXPIRES_TOO_SOON,
                    "Every code expires within %d days".formatted(pool.minimumUsableDays()));
        }
        if (c.coveredByPool(funding.usableCodes(poolId, minExpiry))) {
            funding.update(c);
            publishCommitted(c);
        }
        for (UUID rewardId : rewards.waitingForCode(c.id(), config.jobs().batch())) {
            Reward r = rewards.lock(rewardId).orElseThrow();
            if (!fulfilment.tryAssignCode(r, c)) {
                break;
            }
        }
        fulfilment.checkPool(c, funding.pool(poolId).orElseThrow());
        return new UploadResult(accepted, rejected);
    }

    /** POST /code-pools/{poolId}/codes/{codeId}/revoke: OWNER of the funder; only available codes. */
    @Transactional
    public void revoke(UUID poolId, UUID codeId, Caller caller) {
        CodePool pool = funding.pool(poolId).orElseThrow(Problems::commitmentNotFound);
        FundingCommitment c = lockedCommitment(pool.commitmentId());
        caller.requireOrgRole(c.funderOrganisationId(), OWNER);
        RewardCode code = funding.code(poolId, codeId).orElseThrow(Problems::commitmentNotFound);
        if (code.state() == CodeState.REVOKED) {
            return;
        }
        if (code.state() != CodeState.AVAILABLE) {
            throw invalid("codeId", "ASSIGNED", "An assigned code cannot be revoked");
        }
        funding.revokeCode(codeId);
        fulfilment.checkPool(c, pool);
    }

    /** GET /code-pools/{poolId}: the funder's owners and members; counts only, never values. */
    @Transactional
    public PoolView pool(UUID poolId, Caller caller) {
        CodePool pool = funding.pool(poolId).orElseThrow(Problems::commitmentNotFound);
        caller.requireOrgRole(pool.funderOrganisationId(), OWNER, MEMBER);
        return new PoolView(pool, poolCounts.counts(poolId));
    }

    /**
     * POST /internal/v1/code-pools/{poolId}/allocations (service): bootcamp seat codes, assigned at once. All or
     * nothing: POOL_INSUFFICIENT when the pool cannot cover the quantity.
     */
    @Transactional
    public AllocationView allocate(UUID poolId, Caller caller, UUID idempotencyKey, UUID personId, int quantity) {
        caller.requireService();
        CodePool pool = funding.pool(poolId).orElseThrow(Problems::commitmentNotFound);
        FundingCommitment c = lockedCommitment(pool.commitmentId());
        Optional<UUID> earlier = idempotency.find(idempotencyKey, ALLOCATE_OPERATION, caller.subject());
        List<UUID> rewardIds = new ArrayList<>();
        UUID allocationId = earlier.orElseGet(Ids::newId);
        if (earlier.isEmpty()) {
            if (!c.committed() || funding.usableCodes(poolId, pool.minimumExpiry(fulfilment.now())) < quantity) {
                throw Errors.conflict(RewardErrors.POOL_INSUFFICIENT, "The pool does not cover " + quantity);
            }
            for (int i = 0; i < quantity; i++) {
                Reward r = Reward.allocated(Ids.newId(), personId, allocationId, c, fulfilment.now());
                rewards.insert(r);
                fulfilment.transitioned(r, new Transition(null, r.state()), null,
                        "ALLOCATED");
                if (!fulfilment.tryAssignCode(r, c)) {
                    throw Errors.conflict(RewardErrors.POOL_INSUFFICIENT, "The pool does not cover " + quantity);
                }
                rewardIds.add(r.id());
            }
            idempotency.remember(idempotencyKey, ALLOCATE_OPERATION, caller.subject(), allocationId);
        } else {
            rewardIds.addAll(rewards.ofAllocation(allocationId));
        }
        return new AllocationView(allocationId, poolId, personId, rewardIds);
    }

    /** RewardOfferRemoved: a pending commitment for it is withdrawn; a committed offer cannot be removed. */
    void offerRemoved(UUID offerId) {
        funding.liveCommitmentForOffer(offerId).flatMap(c -> funding.lockCommitment(c.id()))
                .ifPresent(this::withdrawCommitment);
    }

    private void withdrawCommitment(FundingCommitment c) {
        CommitmentStatus before = c.withdraw();
        funding.update(c);
        if (c.poolId() != null) {
            funding.revokeAvailableCodes(c.poolId());
            poolCache.evictAfterCommit(c.poolId());
        }
        if (before == CommitmentStatus.COMMITTED) {
            outbox.publish(RewardEvents.COMMITMENT_WITHDRAWN, c.id(),
                    new RewardEvents.RewardCommitmentWithdrawn(c.id(), c.projectId(), c.rewardOfferId()));
        }
    }

    private void publishCommitted(FundingCommitment c) {
        outbox.publish(RewardEvents.COMMITTED, c.id(), new RewardEvents.RewardCommitted(c.id(), c.projectId(),
                c.rewardOfferId(), c.funderOrganisationId(), c.quantity()));
    }

    private void requireFundingOpen(UUID projectId) {
        String status = projects.status(projectId).orElse("DRAFT");
        if (!FUNDING_OPEN.contains(status)) {
            throw Errors.conflict(RewardErrors.COMMITMENT_LOCKED,
                    "Commitments cannot change while the project is " + status);
        }
    }

    private FundingCommitment lockedCommitment(UUID id) {
        return funding.lockCommitment(id).orElseThrow(Problems::commitmentNotFound);
    }

    private static RuntimeException invalid(String field, String code, String message) {
        return Errors.validation(List.of(new FieldError(field, code, message)));
    }
}
