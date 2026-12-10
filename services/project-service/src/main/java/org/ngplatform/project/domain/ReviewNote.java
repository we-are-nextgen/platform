package org.ngplatform.project.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Written when a moderator returns a project to its owner (LLD 23.2). */
public record ReviewNote(UUID id, UUID projectId, String moderatorSubject, String reasons, OffsetDateTime createdAt) {
}
