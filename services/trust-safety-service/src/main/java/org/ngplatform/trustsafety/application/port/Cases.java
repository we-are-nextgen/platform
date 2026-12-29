package org.ngplatform.trustsafety.application.port;

import org.ngplatform.trustsafety.domain.CaseKind;
import org.ngplatform.trustsafety.domain.CaseStatus;
import org.ngplatform.trustsafety.domain.ModerationCase;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Moderation cases and their notes. */
public interface Cases {

    void save(ModerationCase c);

    /** Writes the case's state and version. */
    void update(ModerationCase c);

    Optional<ModerationCase> find(UUID id);

    /** Reads the case for an update in this transaction. */
    Optional<ModerationCase> lock(UUID id);

    /**
     * The queue: HIGH priority first, then oldest first. Without a status filter, resolved cases are left out.
     */
    List<ModerationCase> queue(CaseKind kind, CaseStatus status, UUID assigneeId, boolean unassigned, UUID after,
                               int limit);

    void addNote(Note note);

    List<Note> notes(UUID caseId);

    /** PersonErased: the person's ID leaves the details, notes and assignments of every case. */
    void erase(UUID personId);

    record Note(UUID id, UUID caseId, UUID authorId, String text, OffsetDateTime createdAt) {
    }
}
