package org.ngplatform.contribution.domain;

import java.util.Objects;
import java.util.UUID;

/** A person's role on a project, kept from ProjectMemberAdded and ProjectMemberRemoved (LLD 23.3). */
public record ProjectMembership(UUID projectId, UUID personId, ProjectRole role, boolean active) {

    public ProjectMembership {
        Objects.requireNonNull(projectId);
        Objects.requireNonNull(personId);
        Objects.requireNonNull(role);
    }

    /** Owners and maintainers verify contributions, so they see every contribution to the project. */
    public boolean verifies() {
        return active && (role == ProjectRole.OWNER || role == ProjectRole.MAINTAINER);
    }
}
