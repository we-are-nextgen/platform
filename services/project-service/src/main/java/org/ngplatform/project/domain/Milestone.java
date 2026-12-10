package org.ngplatform.project.domain;

import org.ngplatform.platform.errors.Errors;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/** A project milestone; signed off by the project owner while the project is IN_PROGRESS. */
public class Milestone {

    private final UUID id;
    private final UUID projectId;
    private int position;
    private String title;
    private String description;
    private LocalDate dueOn;
    private int weight;
    private MilestoneStatus status;
    private UUID signedOffBy;
    private OffsetDateTime signedOffAt;

    public Milestone(UUID id, UUID projectId, int position, String title, String description, LocalDate dueOn,
                     int weight, MilestoneStatus status, UUID signedOffBy, OffsetDateTime signedOffAt) {
        this.id = Objects.requireNonNull(id);
        this.projectId = Objects.requireNonNull(projectId);
        this.position = position;
        this.title = title;
        this.description = description;
        this.dueOn = dueOn;
        this.weight = weight;
        this.status = status;
        this.signedOffBy = signedOffBy;
        this.signedOffAt = signedOffAt;
    }

    public static Milestone plan(UUID id, UUID projectId, int position, String title, String description,
                                 LocalDate dueOn, Integer weight) {
        return new Milestone(id, projectId, position, title, description, dueOn, weight == null ? 1 : weight,
                MilestoneStatus.PLANNED, null, null);
    }

    /** Changes a milestone that is not signed off; status may move between PLANNED and IN_PROGRESS. */
    public void update(String newTitle, String newDescription, LocalDate newDueOn, Integer newWeight,
                       Integer newPosition, MilestoneStatus newStatus) {
        if (status == MilestoneStatus.SIGNED_OFF) {
            throw Errors.conflict(ProjectErrors.INVALID_PROJECT_STATE, "A signed-off milestone cannot change");
        }
        if (newStatus == MilestoneStatus.SIGNED_OFF) {
            throw Errors.conflict(ProjectErrors.INVALID_PROJECT_STATE, "Use sign-off to sign a milestone off");
        }
        title = newTitle != null ? newTitle : title;
        description = newDescription != null ? newDescription : description;
        dueOn = newDueOn != null ? newDueOn : dueOn;
        weight = newWeight != null ? newWeight : weight;
        position = newPosition != null ? newPosition : position;
        status = newStatus != null ? newStatus : status;
    }

    public void signOff(UUID ownerId, OffsetDateTime now) {
        if (status == MilestoneStatus.SIGNED_OFF) {
            throw Errors.conflict(ProjectErrors.INVALID_PROJECT_STATE, "The milestone is already signed off");
        }
        status = MilestoneStatus.SIGNED_OFF;
        signedOffBy = ownerId;
        signedOffAt = now;
    }

    public UUID id() { return id; }
    public UUID projectId() { return projectId; }
    public int position() { return position; }
    public String title() { return title; }
    public String description() { return description; }
    public LocalDate dueOn() { return dueOn; }
    public int weight() { return weight; }
    public MilestoneStatus status() { return status; }
    public UUID signedOffBy() { return signedOffBy; }
    public OffsetDateTime signedOffAt() { return signedOffAt; }
}
