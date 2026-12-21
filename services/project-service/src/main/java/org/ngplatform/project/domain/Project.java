package org.ngplatform.project.domain;

import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.FieldError;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * A project and its state machine (LLD 23.2):
 * DRAFT -submit-> IN_REVIEW -open-> OPEN -start-> IN_PROGRESS <-pause/resume-> PAUSED, IN_PROGRESS -complete->
 * COMPLETED; IN_REVIEW -return-> DRAFT; OPEN, IN_PROGRESS, PAUSED -abandon-> ABANDONED.
 */
public class Project {

    /** States anyone may see (public endpoints). */
    public static final Set<ProjectStatus> PUBLIC = EnumSet.of(ProjectStatus.OPEN, ProjectStatus.IN_PROGRESS,
            ProjectStatus.PAUSED, ProjectStatus.COMPLETED);
    /** States in which a project can be abandoned (by its owner or the inactivity job). */
    public static final Set<ProjectStatus> ABANDONABLE = EnumSet.of(ProjectStatus.OPEN, ProjectStatus.IN_PROGRESS,
            ProjectStatus.PAUSED);
    /** States in which applications are taken (proposed in LLD 23.2, accepted with D40). */
    public static final Set<ProjectStatus> RECRUITING = EnumSet.of(ProjectStatus.OPEN, ProjectStatus.IN_PROGRESS);
    private static final String SUSPENDED_PREFIX = "Suspended: ";
    /** Fields the owner may still change once the project is live. */
    private static final Set<ProjectStatus> LIVE = EnumSet.of(ProjectStatus.OPEN, ProjectStatus.IN_PROGRESS,
            ProjectStatus.PAUSED);

    private final UUID id;
    private final UUID organisationId;
    private final UUID ownerId;
    private String title;
    private String summary;
    private String description;
    private UUID domainId;
    private List<UUID> skillIds;
    private int capacity;
    private String paymentTerms;
    private String agreementTemplateVersion;
    private LocalDate startsOn;
    private LocalDate endsOn;
    private ProjectStatus status;
    private ProjectStatus pausedFrom;
    private String pauseReason;
    private boolean suspended;
    private OffsetDateTime lastActivityAt;
    private OffsetDateTime inactivityWarnedAt;
    private final OffsetDateTime createdAt;
    private long version;

    public Project(UUID id, UUID organisationId, UUID ownerId, String title, String summary, String description,
                   UUID domainId, List<UUID> skillIds, int capacity, String paymentTerms,
                   String agreementTemplateVersion, LocalDate startsOn, LocalDate endsOn, ProjectStatus status,
                   ProjectStatus pausedFrom, String pauseReason, boolean suspended, OffsetDateTime lastActivityAt,
                   OffsetDateTime inactivityWarnedAt, OffsetDateTime createdAt, long version) {
        this.id = Objects.requireNonNull(id);
        this.organisationId = Objects.requireNonNull(organisationId);
        this.ownerId = Objects.requireNonNull(ownerId);
        this.title = title;
        this.summary = summary;
        this.description = description;
        this.domainId = domainId;
        this.skillIds = List.copyOf(skillIds == null ? List.of() : skillIds);
        this.capacity = capacity;
        this.paymentTerms = paymentTerms;
        this.agreementTemplateVersion = agreementTemplateVersion;
        this.startsOn = startsOn;
        this.endsOn = endsOn;
        this.status = Objects.requireNonNull(status);
        this.pausedFrom = pausedFrom;
        this.pauseReason = pauseReason;
        this.suspended = suspended;
        this.lastActivityAt = lastActivityAt;
        this.inactivityWarnedAt = inactivityWarnedAt;
        this.createdAt = createdAt;
        this.version = version;
    }

    /** A new project in DRAFT; its owner becomes its first member (see {@link ProjectMember#owner}). */
    public static Project create(UUID id, UUID organisationId, UUID ownerId, ProjectDraft draft, OffsetDateTime now) {
        Project p = new Project(id, organisationId, ownerId, draft.title(), draft.summary(), draft.description(),
                draft.domainId(), draft.skillIds(), draft.capacity() == null ? 1 : draft.capacity(),
                draft.paymentTerms(), null, draft.startsOn(), draft.endsOn(), ProjectStatus.DRAFT, null, null, false,
                now, null, now, 0);
        p.checkDates();
        return p;
    }

    /** PATCH: every field in DRAFT; description, capacity and end date once live; nothing otherwise. */
    public void update(ProjectDraft c, int memberCount) {
        if (status == ProjectStatus.DRAFT) {
            title = c.title() != null ? c.title() : title;
            summary = c.summary() != null ? c.summary() : summary;
            domainId = c.domainId() != null ? c.domainId() : domainId;
            skillIds = c.skillIds() != null ? List.copyOf(c.skillIds()) : skillIds;
            paymentTerms = c.paymentTerms() != null ? c.paymentTerms() : paymentTerms;
            startsOn = c.startsOn() != null ? c.startsOn() : startsOn;
        } else if (LIVE.contains(status)) {
            if (c.title() != null || c.summary() != null || c.domainId() != null || c.skillIds() != null
                    || c.paymentTerms() != null || c.startsOn() != null) {
                throw invalidState("Only the description, capacity and end date can change once the project is open");
            }
        } else {
            throw invalidState("The project can no longer be edited in state " + status);
        }
        description = c.description() != null ? c.description() : description;
        endsOn = c.endsOn() != null ? c.endsOn() : endsOn;
        if (c.capacity() != null) {
            if (c.capacity() < memberCount) {
                throw invalidState("Capacity cannot be below the current number of members (" + memberCount + ")");
            }
            capacity = c.capacity();
        }
        checkDates();
    }

    /** DRAFT -> IN_REVIEW: organisation vetted; a milestone, a skill, payment terms and a reward offer. */
    public StateChange submit(boolean organisationVetted, int milestones, int liveOffers) {
        require(ProjectStatus.DRAFT, "submit");
        if (!organisationVetted) {
            throw Errors.conflict(ProjectErrors.ORGANISATION_NOT_VETTED, "The organisation is not vetted yet");
        }
        if (milestones == 0 || skillIds.isEmpty() || paymentTerms == null || paymentTerms.isBlank()
                || liveOffers == 0) {
            throw Errors.conflict(ProjectErrors.PROJECT_INCOMPLETE,
                    "A milestone, a skill, payment terms and a reward offer are needed before review");
        }
        return moveTo(ProjectStatus.IN_REVIEW, null);
    }

    /** IN_REVIEW -> DRAFT by a moderator, with reasons (kept as a review note). */
    public StateChange returnToDraft(String reasons) {
        require(ProjectStatus.IN_REVIEW, "return");
        return moveTo(ProjectStatus.DRAFT, shorten(reasons));
    }

    /** IN_REVIEW -> OPEN by a moderator: funded before open, every live offer COMMITTED. */
    public StateChange open(Collection<RewardOffer> offers, OffsetDateTime now) {
        require(ProjectStatus.IN_REVIEW, "open");
        List<RewardOffer> live = offers.stream().filter(o -> o.status() != OfferStatus.WITHDRAWN).toList();
        if (live.isEmpty() || live.stream().anyMatch(o -> o.status() != OfferStatus.COMMITTED)) {
            throw Errors.conflict(ProjectErrors.PROJECT_NOT_FUNDED,
                    "Every reward offer must be committed before the project opens");
        }
        touch(now);
        return moveTo(ProjectStatus.OPEN, null);
    }

    /** OPEN -> IN_PROGRESS: at least one member besides the owner. */
    public StateChange start(int memberCount, OffsetDateTime now) {
        require(ProjectStatus.OPEN, "start");
        if (memberCount < 2) {
            throw invalidState("The project needs at least one member besides the owner before it starts");
        }
        touch(now);
        return moveTo(ProjectStatus.IN_PROGRESS, null);
    }

    public StateChange pause(String reason) {
        require(ProjectStatus.IN_PROGRESS, "pause");
        pausedFrom = status;
        pauseReason = shorten(reason);
        return moveTo(ProjectStatus.PAUSED, pauseReason);
    }

    /** PAUSED -> the state before the pause. Not while trust and safety has the project suspended. */
    public StateChange resume(OffsetDateTime now) {
        require(ProjectStatus.PAUSED, "resume");
        if (suspended) {
            throw invalidState("The project is suspended by trust and safety");
        }
        ProjectStatus back = pausedFrom == null ? ProjectStatus.IN_PROGRESS : pausedFrom;
        pausedFrom = null;
        pauseReason = null;
        touch(now);
        return moveTo(back, null);
    }

    /** SanctionApplied PROJECT_SUSPENSION: OPEN or IN_PROGRESS projects pause; null when nothing changes. */
    public StateChange suspend(String reason) {
        suspended = true;
        if (status != ProjectStatus.OPEN && status != ProjectStatus.IN_PROGRESS) {
            return null;
        }
        pausedFrom = status;
        pauseReason = shorten(SUSPENDED_PREFIX + (reason == null ? "trust and safety" : reason));
        return moveTo(ProjectStatus.PAUSED, pauseReason);
    }

    /**
     * SanctionLifted PROJECT_SUSPENSION: the project may continue. It stays PAUSED until its owner resumes it, since
     * the team may need to regroup first. Returns false when the project was not suspended.
     */
    public boolean liftSuspension() {
        if (!suspended) {
            return false;
        }
        suspended = false;
        if (status == ProjectStatus.PAUSED && pauseReason != null && pauseReason.startsWith(SUSPENDED_PREFIX)) {
            pauseReason = "Suspension lifted";
        }
        return true;
    }

    /** IN_PROGRESS -> COMPLETED: every milestone SIGNED_OFF. */
    public StateChange complete(Collection<Milestone> milestones, OffsetDateTime now) {
        require(ProjectStatus.IN_PROGRESS, "complete");
        if (milestones.isEmpty() || milestones.stream().anyMatch(m -> m.status() != MilestoneStatus.SIGNED_OFF)) {
            throw Errors.conflict(ProjectErrors.MILESTONES_OPEN,
                    "Every milestone must be signed off before the project completes");
        }
        touch(now);
        return moveTo(ProjectStatus.COMPLETED, null);
    }

    public StateChange abandon(String reason) {
        if (!ABANDONABLE.contains(status)) {
            throw invalidState("A project in state " + status + " cannot be abandoned");
        }
        pausedFrom = null;
        return moveTo(ProjectStatus.ABANDONED, shorten(reason));
    }

    /** Contributions, attestations, member changes and owner actions count as activity. */
    public void touch(OffsetDateTime at) {
        if (lastActivityAt == null || at.isAfter(lastActivityAt)) {
            lastActivityAt = at;
            inactivityWarnedAt = null;
        }
    }

    /** True when the project should get the inactivity warning now (once per quiet period). */
    public boolean needsInactivityWarning(OffsetDateTime now, Duration warnAfter) {
        return ABANDONABLE.contains(status) && inactivityWarnedAt == null
                && !lastActivityAt.plus(warnAfter).isAfter(now);
    }

    public void markInactivityWarned(OffsetDateTime now) {
        inactivityWarnedAt = now;
    }

    /** True when the inactivity job should abandon the project (warning given, quiet past the limit). */
    public boolean isInactive(OffsetDateTime now, Duration abandonAfter) {
        return ABANDONABLE.contains(status) && inactivityWarnedAt != null
                && !lastActivityAt.plus(abandonAfter).isAfter(now);
    }

    public boolean isPublic() {
        return PUBLIC.contains(status);
    }

    public boolean isRecruiting() {
        return RECRUITING.contains(status);
    }

    /** Milestones and reward offers are planned before review; milestones can still be added while live. */
    public void requireMilestonesEditable() {
        if (status != ProjectStatus.DRAFT && !LIVE.contains(status)) {
            throw invalidState("Milestones cannot change in state " + status);
        }
    }

    /** Reward offers change only before the project opens (LLD 23.2). */
    public void requireOffersEditable() {
        if (status != ProjectStatus.DRAFT && status != ProjectStatus.IN_REVIEW) {
            throw invalidState("Reward offers can change only before the project opens");
        }
    }

    public void requireInProgress(String action) {
        require(ProjectStatus.IN_PROGRESS, action);
    }

    private void require(ProjectStatus expected, String action) {
        if (status != expected) {
            throw invalidState("Cannot " + action + " a project in state " + status);
        }
    }

    private StateChange moveTo(ProjectStatus to, String reason) {
        StateChange change = new StateChange(status, to, reason);
        status = to;
        return change;
    }

    private void checkDates() {
        if (startsOn != null && endsOn != null && endsOn.isBefore(startsOn)) {
            throw Errors.validation(List.of(new FieldError("endsOn", "BEFORE_START",
                    "The end date is before the start date")));
        }
    }

    static String shorten(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= 200 ? text : text.substring(0, 197) + "...";
    }

    static RuntimeException invalidState(String detail) {
        return Errors.conflict(ProjectErrors.INVALID_PROJECT_STATE, detail);
    }

    public UUID id() { return id; }
    public UUID organisationId() { return organisationId; }
    public UUID ownerId() { return ownerId; }
    public String title() { return title; }
    public String summary() { return summary; }
    public String description() { return description; }
    public UUID domainId() { return domainId; }
    public List<UUID> skillIds() { return skillIds; }
    public int capacity() { return capacity; }
    public String paymentTerms() { return paymentTerms; }
    public String agreementTemplateVersion() { return agreementTemplateVersion; }
    public LocalDate startsOn() { return startsOn; }
    public LocalDate endsOn() { return endsOn; }
    public ProjectStatus status() { return status; }
    public ProjectStatus pausedFrom() { return pausedFrom; }
    public String pauseReason() { return pauseReason; }
    public boolean suspended() { return suspended; }
    public OffsetDateTime lastActivityAt() { return lastActivityAt; }
    public OffsetDateTime inactivityWarnedAt() { return inactivityWarnedAt; }
    public OffsetDateTime createdAt() { return createdAt; }
    public long version() { return version; }

    /** Set by the repository after a save (optimistic locking, ETag). */
    public void versionIs(long newVersion) { version = newVersion; }
}
