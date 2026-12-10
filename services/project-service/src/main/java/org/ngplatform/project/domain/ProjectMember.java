package org.ngplatform.project.domain;

import org.ngplatform.platform.errors.Errors;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/** A person on a project team. Leaving keeps the row with leftAt set (history for attestations). */
public class ProjectMember {

    private final UUID id;
    private final UUID projectId;
    private final UUID personId;
    private final ProjectRole role;
    private final OffsetDateTime joinedAt;
    private OffsetDateTime leftAt;

    public ProjectMember(UUID id, UUID projectId, UUID personId, ProjectRole role, OffsetDateTime joinedAt,
                         OffsetDateTime leftAt) {
        this.id = Objects.requireNonNull(id);
        this.projectId = Objects.requireNonNull(projectId);
        this.personId = Objects.requireNonNull(personId);
        this.role = Objects.requireNonNull(role);
        this.joinedAt = joinedAt;
        this.leftAt = leftAt;
    }

    /** The owner is a member from creation (LLD 23.2). */
    public static ProjectMember owner(UUID id, Project project, OffsetDateTime now) {
        return new ProjectMember(id, project.id(), project.ownerId(), ProjectRole.OWNER, now, null);
    }

    public static ProjectMember join(UUID id, UUID projectId, UUID personId, OffsetDateTime now) {
        return new ProjectMember(id, projectId, personId, ProjectRole.MEMBER, now, null);
    }

    /** Removal by the owner; the owner cannot remove themselves (abandon or complete the project instead). */
    public void remove(OffsetDateTime now) {
        if (role == ProjectRole.OWNER) {
            throw Errors.conflict(ProjectErrors.INVALID_PROJECT_STATE, "The owner cannot be removed from the project");
        }
        leftAt = now;
    }

    public boolean active() {
        return leftAt == null;
    }

    public UUID id() { return id; }
    public UUID projectId() { return projectId; }
    public UUID personId() { return personId; }
    public ProjectRole role() { return role; }
    public OffsetDateTime joinedAt() { return joinedAt; }
    public OffsetDateTime leftAt() { return leftAt; }
}
