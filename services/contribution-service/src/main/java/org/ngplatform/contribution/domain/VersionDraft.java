package org.ngplatform.contribution.domain;

import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.FieldError;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

/** What the contributor writes for one version: title, scope, optional outcome and dates, 1 to max skills. */
public record VersionDraft(String title, String scope, String outcome, LocalDate startedOn, LocalDate endedOn,
                           List<UUID> skillIds) {

    public VersionDraft {
        skillIds = skillIds == null ? List.of() : List.copyOf(new LinkedHashSet<>(skillIds));
    }

    /**
     * At least one skill (VALIDATION_FAILED), at most maxSkills (TOO_MANY_SKILLS, LLD 23.3: 5 by default),
     * and the end date not before the start date.
     */
    public void check(int maxSkills) {
        List<FieldError> errors = new ArrayList<>();
        if (skillIds.isEmpty()) {
            errors.add(new FieldError("skillIds", "REQUIRED", "Name at least one skill"));
        }
        if (startedOn != null && endedOn != null && endedOn.isBefore(startedOn)) {
            errors.add(new FieldError("endedOn", "INVALID", "The end date is before the start date"));
        }
        if (!errors.isEmpty()) {
            throw Errors.validation(errors);
        }
        if (skillIds.size() > maxSkills) {
            throw Errors.unprocessable(ContributionErrors.TOO_MANY_SKILLS,
                    "At most " + maxSkills + " skills per contribution");
        }
    }
}
