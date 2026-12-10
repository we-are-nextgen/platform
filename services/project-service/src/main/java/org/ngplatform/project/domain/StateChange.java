package org.ngplatform.project.domain;

/** One transition of the project state machine, published as ProjectStateChanged. */
public record StateChange(ProjectStatus from, ProjectStatus to, String reason) {
}
