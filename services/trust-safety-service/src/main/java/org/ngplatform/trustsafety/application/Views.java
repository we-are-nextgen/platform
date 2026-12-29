package org.ngplatform.trustsafety.application;

import org.ngplatform.trustsafety.application.port.Cases.Note;
import org.ngplatform.trustsafety.domain.ModerationCase;
import org.ngplatform.trustsafety.domain.Sanction;

import java.util.List;
import java.util.UUID;

/** What the use cases return to the API layer. */
public final class Views {

    private Views() {
    }

    public record CaseView(ModerationCase moderationCase, List<Note> notes, List<UUID> sanctionIds) {
    }

    /** appealStatus is NONE, OPEN, UPHELD or DISMISSED. */
    public record SanctionView(Sanction sanction, String appealStatus) {
    }
}
