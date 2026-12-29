package org.ngplatform.reward.api;

import jakarta.enterprise.context.ApplicationScoped;
import org.ngplatform.reward.api.generated.model.Allocation;
import org.ngplatform.reward.api.generated.model.ClaimedReward;
import org.ngplatform.reward.api.generated.model.CodePool;
import org.ngplatform.reward.api.generated.model.CodeRejection;
import org.ngplatform.reward.api.generated.model.CodeUploadResult;
import org.ngplatform.reward.api.generated.model.FundingCommitment;
import org.ngplatform.reward.api.generated.model.FundingCommitmentPage;
import org.ngplatform.reward.api.generated.model.FundingMethod;
import org.ngplatform.reward.api.generated.model.PoolCounts;
import org.ngplatform.reward.api.generated.model.Reward;
import org.ngplatform.reward.api.generated.model.RewardPage;
import org.ngplatform.reward.api.generated.model.RewardState;
import org.ngplatform.reward.api.generated.model.RewardType;
import org.ngplatform.reward.application.Views;
import org.ngplatform.reward.application.port.Page;

/** Use case results to the generated contract models. */
@ApplicationScoped
public class ApiMapper {

    public FundingCommitment commitment(org.ngplatform.reward.domain.FundingCommitment c) {
        return new FundingCommitment().id(c.id()).projectId(c.projectId()).rewardOfferId(c.rewardOfferId())
                .funderOrganisationId(c.funderOrganisationId()).type(RewardType.fromString(c.type().name()))
                .quantity(c.quantity()).method(FundingMethod.fromString(c.method().name()))
                .status(FundingCommitment.StatusEnum.fromString(c.status().name())).poolId(c.poolId())
                .acceptedBy(c.acceptedBy()).acceptedAt(c.acceptedAt()).version(c.version());
    }

    public FundingCommitmentPage commitments(Page<org.ngplatform.reward.domain.FundingCommitment> page) {
        return new FundingCommitmentPage().items(page.items().stream().map(this::commitment).toList())
                .nextCursor(page.nextCursor());
    }

    public Reward reward(org.ngplatform.reward.domain.Reward r) {
        return new Reward().id(r.id()).contributionId(r.contributionId()).projectId(r.projectId())
                .commitmentId(r.commitmentId()).type(RewardType.fromString(r.type().name()))
                .state(RewardState.fromString(r.state().name()))
                .holdReasons(r.holds().stream().map(h -> Reward.HoldReasonsEnum.fromString(h.name())).toList())
                .dueOn(r.dueOn()).deliveredAt(r.deliveredAt()).fulfilledAt(r.fulfilledAt())
                .problemCaseId(r.problemCaseId()).createdAt(r.createdAt()).version(r.version());
    }

    public RewardPage rewards(Page<org.ngplatform.reward.domain.Reward> page) {
        return new RewardPage().items(page.items().stream().map(this::reward).toList())
                .nextCursor(page.nextCursor());
    }

    public CodePool pool(Views.PoolView v) {
        var p = v.pool();
        var c = v.counts();
        return new CodePool().id(p.id()).commitmentId(p.commitmentId()).funderOrganisationId(p.funderOrganisationId())
                .type(RewardType.fromString(p.type().name())).description(p.description())
                .minimumUsableDays(p.minimumUsableDays())
                .counts(new PoolCounts().available(c.available()).assigned(c.assigned()).revoked(c.revoked())
                        .expiringSoon(c.expiringSoon()).openDemand(c.openDemand()));
    }

    public CodeUploadResult upload(Views.UploadResult r) {
        return new CodeUploadResult().accepted(r.accepted())
                .rejected(r.rejected().stream().map(x -> new CodeRejection().index(x.index()).code(x.code()))
                        .toList());
    }

    public ClaimedReward claimed(Views.RevealedCode c) {
        return new ClaimedReward().rewardId(c.rewardId()).code(c.code()).valueHint(c.valueHint())
                .expiresAt(c.expiresAt()).instructions(c.instructions());
    }

    public Allocation allocation(Views.AllocationView a) {
        return new Allocation().allocationId(a.allocationId()).poolId(a.poolId()).personId(a.personId())
                .rewardIds(a.rewardIds());
    }
}
