package org.ngplatform.contribution.domain;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** What contribution-service knows about a project, kept from ProjectStateChanged (LLD 23.3). */
public record ProjectSnapshot(UUID projectId, UUID organisationId, ProjectState state) {

    public ProjectSnapshot {
        Objects.requireNonNull(projectId);
        Objects.requireNonNull(state);
    }

    /** True when contributions may be submitted in this state (configurable; OPEN and IN_PROGRESS by default). */
    public boolean acceptsContributions(Set<ProjectState> active) {
        return active.contains(state);
    }
}
