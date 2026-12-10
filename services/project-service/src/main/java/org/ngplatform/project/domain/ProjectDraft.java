package org.ngplatform.project.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Fields a project owner writes. In an update a null field means "unchanged". */
public record ProjectDraft(String title, String summary, String description, UUID domainId, List<UUID> skillIds,
                           Integer capacity, String paymentTerms, LocalDate startsOn, LocalDate endsOn) {
}
