package org.ngplatform.contribution.domain;

import org.ngplatform.platform.errors.Errors;

import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * A contribution record and its state machine (LLD 23.3). Records are append-only: an edit adds a version,
 * nothing is deleted except by erasure.
 * <pre>
 * SUBMITTED -attest-> VERIFIED -dispute-> DISPUTED -case-> VERIFIED or REJECTED
 * SUBMITTED -request changes-> CHANGES_REQUESTED -new version-> SUBMITTED
 * SUBMITTED -reject-> REJECTED
 * any but REJECTED -withdraw-> WITHDRAWN (while no reward is delivered)
 * </pre>
 * Level: 0 when submitted, 1 when every repository item is machine-verified, 2 or 3 by attestation.
 */
public class Contribution {

    /** States in which the contributor may add a version or evidence. */
    public static final Set<ContributionStatus> EDITABLE =
            EnumSet.of(ContributionStatus.SUBMITTED, ContributionStatus.CHANGES_REQUESTED);

    private final UUID id;
    private final UUID contributorId;
    private final UUID projectId;
    private final UUID milestoneId;
    private final ContributionType type;
    private int currentVersion;
    private int level;
    private ContributionStatus status;
    private Visibility visibility;
    private final OffsetDateTime submittedAt;
    private OffsetDateTime verifiedAt;
    private boolean rewardDelivered;
    private long version;

    public Contribution(UUID id, UUID contributorId, UUID projectId, UUID milestoneId, ContributionType type,
                        int currentVersion, int level, ContributionStatus status, Visibility visibility,
                        OffsetDateTime submittedAt, OffsetDateTime verifiedAt, boolean rewardDelivered,
                        long version) {
        this.id = Objects.requireNonNull(id);
        this.contributorId = Objects.requireNonNull(contributorId);
        this.projectId = Objects.requireNonNull(projectId);
        this.milestoneId = milestoneId;
        this.type = Objects.requireNonNull(type);
        this.currentVersion = currentVersion;
        this.level = level;
        this.status = Objects.requireNonNull(status);
        this.visibility = Objects.requireNonNull(visibility);
        this.submittedAt = submittedAt;
        this.verifiedAt = verifiedAt;
        this.rewardDelivered = rewardDelivered;
        this.version = version;
    }

    /** A new contribution at version 1, SUBMITTED, level 0; visible to the project unless the contributor chose. */
    public static Contribution submit(UUID id, UUID contributorId, UUID projectId, UUID milestoneId,
                                      ContributionType type, Visibility visibility, OffsetDateTime now) {
        return new Contribution(id, contributorId, projectId, milestoneId, type, 1, 0, ContributionStatus.SUBMITTED,
                visibility == null ? Visibility.PROJECT : visibility, now, null, false, 0);
    }

    /** A new version while SUBMITTED or CHANGES_REQUESTED; the contribution is SUBMITTED again. */
    public int addVersion() {
        requireEditable("add a version");
        currentVersion++;
        status = ContributionStatus.SUBMITTED;
        return currentVersion;
    }

    /** Evidence goes to the current version, while the contribution can still change. */
    public int evidenceVersion() {
        requireEditable("add evidence");
        return currentVersion;
    }

    public void changeVisibility(Visibility to) {
        if (status == ContributionStatus.WITHDRAWN) {
            throw invalidState("A withdrawn contribution is not shown to anyone");
        }
        visibility = Objects.requireNonNull(to);
    }

    /** Any state but REJECTED (and WITHDRAWN itself), while no reward for it is delivered (RewardDelivered). */
    public void withdraw() {
        if (status == ContributionStatus.REJECTED || status == ContributionStatus.WITHDRAWN) {
            throw invalidState("A " + status + " contribution cannot be withdrawn");
        }
        if (rewardDelivered) {
            throw Errors.conflict(ContributionErrors.REWARD_ALREADY_DELIVERED,
                    "The reward for this contribution was delivered");
        }
        status = ContributionStatus.WITHDRAWN;
    }

    /** RewardDelivered: from now on the record can no longer be withdrawn. */
    public void rewardDelivered() {
        rewardDelivered = true;
    }

    /**
     * Level 1 (LLD 23.3): while the record can still change and holds no higher level, when it has repository
     * evidence and every repository item is machine-verified. The level is not lowered when unverified evidence
     * is added later; attestation looks at the evidence itself. Returns true when the level changed.
     */
    public boolean checkMachineVerified(List<Evidence> evidence) {
        if (!EDITABLE.contains(status) || level > 0) {
            return false;
        }
        var fromRepository = evidence.stream().filter(e -> e.kind().fromRepository()).toList();
        if (fromRepository.isEmpty() || !fromRepository.stream().allMatch(Evidence::machineVerified)) {
            return false;
        }
        level = 1;
        return true;
    }

    /** A verifier decides on the current version; only a SUBMITTED record waits for a decision. */
    public void requireAwaitingDecision() {
        if (status != ContributionStatus.SUBMITTED) {
            throw invalidState("Only a submitted contribution can be decided on; it is " + status);
        }
    }

    /** ATTEST: VERIFIED at the granted level (2 or 3). */
    public void attest(int grantedLevel, OffsetDateTime now) {
        requireAwaitingDecision();
        level = grantedLevel;
        status = ContributionStatus.VERIFIED;
        verifiedAt = now;
    }

    /** REJECT: final, except that the contributor still sees it. */
    public void reject() {
        requireAwaitingDecision();
        status = ContributionStatus.REJECTED;
    }

    /** REQUEST_CHANGES: the contributor submits a new version, which makes it SUBMITTED again. */
    public void requestChanges() {
        requireAwaitingDecision();
        status = ContributionStatus.CHANGES_REQUESTED;
    }

    /** A dispute is raised against a VERIFIED record. */
    public void dispute() {
        if (status != ContributionStatus.VERIFIED) {
            throw invalidState("Only a verified contribution can be disputed; it is " + status);
        }
        status = ContributionStatus.DISPUTED;
    }

    /**
     * DisputeResolved: DISMISSED makes the record VERIFIED again; UPHELD rejects it, and the level falls back to
     * what the machine checks give (1 when every repository item is verified, else 0). A record withdrawn while
     * disputed stays withdrawn. Returns false when nothing changed.
     */
    public boolean disputeResolved(boolean upheld, List<Evidence> evidence) {
        if (status != ContributionStatus.DISPUTED) {
            return false;
        }
        if (!upheld) {
            status = ContributionStatus.VERIFIED;
            return true;
        }
        status = ContributionStatus.REJECTED;
        var fromRepository = evidence.stream().filter(e -> e.kind().fromRepository()).toList();
        level = !fromRepository.isEmpty() && fromRepository.stream().allMatch(Evidence::machineVerified) ? 1 : 0;
        return true;
    }

    public boolean isContributor(UUID personId) {
        return contributorId.equals(personId);
    }

    private void requireEditable(String action) {
        if (!EDITABLE.contains(status)) {
            throw invalidState("Cannot " + action + " in state " + status);
        }
    }

    private static RuntimeException invalidState(String detail) {
        return Errors.conflict(ContributionErrors.INVALID_CONTRIBUTION_STATE, detail);
    }

    /** Set by the repository after saving. */
    public void versionIs(long v) {
        this.version = v;
    }

    public UUID id() { return id; }
    public UUID contributorId() { return contributorId; }
    public UUID projectId() { return projectId; }
    public UUID milestoneId() { return milestoneId; }
    public ContributionType type() { return type; }
    public int currentVersion() { return currentVersion; }
    public int level() { return level; }
    public ContributionStatus status() { return status; }
    public Visibility visibility() { return visibility; }
    public OffsetDateTime submittedAt() { return submittedAt; }
    public OffsetDateTime verifiedAt() { return verifiedAt; }
    public boolean isRewardDelivered() { return rewardDelivered; }
    public long version() { return version; }
}
