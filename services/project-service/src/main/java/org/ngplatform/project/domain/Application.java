package org.ngplatform.project.domain;

import org.ngplatform.platform.errors.Errors;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** A person's application to join a project. One open (SUBMITTED) application per person and project. */
public class Application {

    private final UUID id;
    private final UUID projectId;
    private final UUID personId;
    private String motivation;
    private final List<UUID> skillIds;
    private ApplicationStatus status;
    private UUID decidedBy;
    private String reason;
    private final OffsetDateTime createdAt;
    private OffsetDateTime decidedAt;
    private OffsetDateTime remindedAt;
    private long version;

    public Application(UUID id, UUID projectId, UUID personId, String motivation, List<UUID> skillIds,
                       ApplicationStatus status, UUID decidedBy, String reason, OffsetDateTime createdAt,
                       OffsetDateTime decidedAt, OffsetDateTime remindedAt, long version) {
        this.id = Objects.requireNonNull(id);
        this.projectId = Objects.requireNonNull(projectId);
        this.personId = Objects.requireNonNull(personId);
        this.motivation = motivation;
        this.skillIds = List.copyOf(skillIds == null ? List.of() : skillIds);
        this.status = status;
        this.decidedBy = decidedBy;
        this.reason = reason;
        this.createdAt = createdAt;
        this.decidedAt = decidedAt;
        this.remindedAt = remindedAt;
        this.version = version;
    }

    /**
     * Applies to a recruiting project with room left; the applicant is not a member and has no open application.
     */
    public static Application submit(UUID id, Project project, UUID personId, String motivation,
                                     List<UUID> skillIds, int memberCount, boolean isMember, boolean hasOpen,
                                     OffsetDateTime now) {
        if (!project.isRecruiting()) {
            throw Errors.conflict(ProjectErrors.INVALID_PROJECT_STATE, "The project is not taking applications");
        }
        if (memberCount >= project.capacity()) {
            throw Errors.conflict(ProjectErrors.PROJECT_FULL, "The project has reached its capacity");
        }
        if (isMember || hasOpen) {
            throw Errors.conflict(ProjectErrors.APPLICATION_EXISTS,
                    isMember ? "You are already a member of this project"
                            : "You already have an open application to this project");
        }
        return new Application(id, project.id(), personId, motivation, skillIds, ApplicationStatus.SUBMITTED, null,
                null, now, null, null, 0);
    }

    /** Accept: the project must still have room (capacity checked again at decision time). */
    public void accept(UUID ownerId, String why, Project project, int memberCount, OffsetDateTime now) {
        requireOpen();
        if (!project.isRecruiting()) {
            throw Errors.conflict(ProjectErrors.INVALID_PROJECT_STATE, "The project is not taking members");
        }
        if (memberCount >= project.capacity()) {
            throw Errors.conflict(ProjectErrors.PROJECT_FULL, "The project has reached its capacity");
        }
        decide(ApplicationStatus.ACCEPTED, ownerId, why, now);
    }

    public void decline(UUID ownerId, String why, OffsetDateTime now) {
        requireOpen();
        decide(ApplicationStatus.DECLINED, ownerId, why, now);
    }

    public void withdraw(OffsetDateTime now) {
        requireOpen();
        decide(ApplicationStatus.WITHDRAWN, personId, null, now);
    }

    /** PersonErased: an open application is withdrawn, and what the person or the owner wrote is removed. */
    public void erase(OffsetDateTime now) {
        if (isOpen()) {
            withdraw(now);
        }
        motivation = "";
        reason = null;
    }

    public boolean isOpen() {
        return status == ApplicationStatus.SUBMITTED;
    }

    public void markReminded(OffsetDateTime now) {
        remindedAt = now;
    }

    private void requireOpen() {
        if (!isOpen()) {
            throw Errors.conflict(ProjectErrors.INVALID_APPLICATION_STATE, "The application is no longer open");
        }
    }

    private void decide(ApplicationStatus to, UUID by, String why, OffsetDateTime now) {
        status = to;
        decidedBy = by;
        reason = Project.shorten(why);
        decidedAt = now;
    }

    public UUID id() { return id; }
    public UUID projectId() { return projectId; }
    public UUID personId() { return personId; }
    public String motivation() { return motivation; }
    public List<UUID> skillIds() { return skillIds; }
    public ApplicationStatus status() { return status; }
    public UUID decidedBy() { return decidedBy; }
    public String reason() { return reason; }
    public OffsetDateTime createdAt() { return createdAt; }
    public OffsetDateTime decidedAt() { return decidedAt; }
    public OffsetDateTime remindedAt() { return remindedAt; }
    public long version() { return version; }

    public void versionIs(long newVersion) { version = newVersion; }
}
