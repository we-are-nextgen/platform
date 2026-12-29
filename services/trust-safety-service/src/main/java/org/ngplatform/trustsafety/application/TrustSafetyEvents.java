package org.ngplatform.trustsafety.application;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Payloads of contracts/asyncapi.yaml; consumers keep copies, so these change only with the contract. */
public final class TrustSafetyEvents {

    private TrustSafetyEvents() {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record OrganisationVetted(UUID organisationId, String decision, UUID caseId, String reason) {
    }

    public record CaseOpened(UUID caseId, String kind, String subjectType, UUID subjectId, String priority) {
    }

    public record CaseResolved(UUID caseId, String kind, String subjectType, UUID subjectId, String outcome) {
    }

    public record DisputeResolved(UUID caseId, UUID disputeId, UUID contributionId, String outcome, UUID resolvedBy) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SanctionApplied(UUID sanctionId, String subjectType, UUID subjectId, String type, String reason,
                                  OffsetDateTime until) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SanctionLifted(UUID sanctionId, String subjectType, UUID subjectId, String type, String reason,
                                 OffsetDateTime liftedAt) {
    }

    public record IdentityCheckPassed(UUID personId, String provider, OffsetDateTime checkedAt) {
    }

    public record IdentityCheckFailed(UUID personId, String provider, List<String> reasons, OffsetDateTime checkedAt) {
    }
}
