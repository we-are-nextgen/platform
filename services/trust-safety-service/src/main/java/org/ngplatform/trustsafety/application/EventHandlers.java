package org.ngplatform.trustsafety.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.trustsafety.application.port.Cases;
import org.ngplatform.trustsafety.application.port.IdentityChecks;
import org.ngplatform.trustsafety.application.port.Reports;
import org.ngplatform.trustsafety.application.port.Sanctions;
import org.ngplatform.trustsafety.domain.CaseKind;
import org.ngplatform.trustsafety.domain.CasePriority;

import java.util.List;
import java.util.UUID;

/** The events trust-safety-service consumes (asyncapi.yaml); each runs in the inbox's transaction. */
@ApplicationScoped
public class EventHandlers {

    private final CaseOpener opener;
    private final IdentityService identity;
    private final Cases cases;
    private final Sanctions sanctions;
    private final Reports reports;
    private final IdentityChecks checks;

    @Inject
    public EventHandlers(CaseOpener opener, IdentityService identity, Cases cases, Sanctions sanctions,
                         Reports reports, IdentityChecks checks) {
        this.opener = opener;
        this.identity = identity;
        this.cases = cases;
        this.sanctions = sanctions;
        this.reports = reports;
        this.checks = checks;
    }

    /** OrganisationRegistered opens a VETTING case; resolving it publishes OrganisationVetted (LLD 23.7). */
    public void organisationRegistered(UUID organisationId, String name, String type, String country, String website,
                                       UUID registeredBy) {
        opener.open(CaseKind.VETTING, CasePriority.NORMAL, "ORGANISATION", organisationId,
                Details.of("name", name, "type", type, "country", country, "website", website,
                        "registeredBy", registeredBy));
    }

    /** ContributionDisputed opens a DISPUTE case; resolving it publishes DisputeResolved. */
    public void contributionDisputed(UUID contributionId, UUID contributorId, UUID projectId, UUID disputeId,
                                     UUID raisedBy) {
        opener.open(CaseKind.DISPUTE, CasePriority.NORMAL, "CONTRIBUTION", contributionId,
                Details.of("disputeId", disputeId, "contributorId", contributorId, "projectId", projectId,
                        "raisedBy", raisedBy));
    }

    /** IntegrityFlagRaised opens an INTEGRITY case; the flag itself is cleared in contribution-service (#52). */
    public void integrityFlagRaised(UUID flagId, UUID contributionId, UUID contributorId, String kind,
                                    UUID verifierId) {
        opener.open(CaseKind.INTEGRITY, CasePriority.NORMAL, "CONTRIBUTION", contributionId,
                Details.of("flagId", flagId, "flagKind", kind, "contributorId", contributorId,
                        "verifierId", verifierId));
    }

    /** RewardHeld for IDENTITY runs the person's identity check. */
    public void rewardHeld(UUID contributorId, List<String> reasons) {
        if (reasons.contains("IDENTITY")) {
            identity.runFor(contributorId);
        }
    }

    /** RewardProblemReported opens a REWARD_PROBLEM case; reward-service acts on its CaseResolved. */
    public void rewardProblemReported(UUID rewardId, UUID contributorId, UUID funderOrganisationId, String reason) {
        opener.open(CaseKind.REWARD_PROBLEM, CasePriority.NORMAL, "REWARD", rewardId,
                Details.of("contributorId", contributorId, "funderOrganisationId", funderOrganisationId,
                        "reason", reason));
    }

    /** PersonErased: the identity check is deleted; reports, appeals and cases keep no reference to the person. */
    public void personErased(UUID personId) {
        checks.erase(personId);
        reports.erase(personId);
        sanctions.erase(personId);
        cases.erase(personId);
    }
}
