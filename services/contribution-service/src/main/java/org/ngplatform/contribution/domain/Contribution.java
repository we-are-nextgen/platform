package org.ngplatform.contribution.domain;

import org.ngplatform.platform.errors.Errors;

import java.time.OffsetDateTime;
import java.util.EnumSet;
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
    private long version;

    public Contribution(UUID id, UUID contributorId, UUID projectId, UUID milestoneId, ContributionType type,
                        int currentVersion, int level, ContributionStatus status, Visibility visibility,
                        OffsetDateTime submittedAt, OffsetDateTime verifiedAt, long version) {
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
        this.version = version;
    }

    /** A new contribution at version 1, SUBMITTED, level 0; visible to the project unless the contributor chose. */
    public static Contribution submit(UUID id, UUID contributorId, UUID projectId, UUID milestoneId,
                                      ContributionType type, Visibility visibility, OffsetDateTime now) {
        return new Contribution(id, contributorId, projectId, milestoneId, type, 1, 0, ContributionStatus.SUBMITTED,
                visibility == null ? Visibility.PROJECT : visibility, now, null, 0);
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

    /**
     * Any state but REJECTED (and WITHDRAWN itself). Whether a reward was delivered is known from RewardDelivered;
     * that check is added with the reward read model.
     */
    public void withdraw() {
        if (status == ContributionStatus.REJECTED || status == ContributionStatus.WITHDRAWN) {
            throw invalidState("A " + status + " contribution cannot be withdrawn");
        }
        status = ContributionStatus.WITHDRAWN;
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
    public long version() { return version; }
}
