package org.ngplatform.contribution.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;
import org.ngplatform.contribution.application.events.ContributionEvents;
import org.ngplatform.contribution.application.port.AttestationRepository;
import org.ngplatform.contribution.application.port.Caller;
import org.ngplatform.contribution.application.port.ContributionRepository;
import org.ngplatform.contribution.application.port.DisputeRepository;
import org.ngplatform.contribution.application.port.ProjectDirectory;
import org.ngplatform.contribution.application.port.SummaryCache;
import org.ngplatform.contribution.domain.Contribution;
import org.ngplatform.contribution.domain.ContributionErrors;
import org.ngplatform.contribution.domain.Dispute;
import org.ngplatform.contribution.domain.ProjectMembership;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.SharedErrorCodes;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Disputes about verified contributions (LLD 23.3). ContributionDisputed opens a case in trust-safety-service;
 * its DisputeResolved makes the record VERIFIED again (DISMISSED) or REJECTED (UPHELD).
 */
@ApplicationScoped
public class DisputeService {

    private static final Logger LOG = Logger.getLogger(DisputeService.class);

    private final ContributionRepository contributions;
    private final DisputeRepository disputes;
    private final AttestationRepository attestations;
    private final ProjectDirectory projects;
    private final ContributionAccess access;
    private final SummaryCache summaries;
    private final Outbox outbox;
    private final Clock clock;

    @Inject
    public DisputeService(ContributionRepository contributions, DisputeRepository disputes,
                          AttestationRepository attestations, ProjectDirectory projects, ContributionAccess access,
                          SummaryCache summaries,
                          @PlatformModule("contribution") Outbox outbox, Clock clock) {
        this.contributions = contributions;
        this.disputes = disputes;
        this.attestations = attestations;
        this.projects = projects;
        this.access = access;
        this.summaries = summaries;
        this.outbox = outbox;
        this.clock = clock;
    }

    /**
     * x-protection project members, the verifier, staff moderator. One open dispute per record (DISPUTE_EXISTS);
     * only a VERIFIED record can be disputed (INVALID_CONTRIBUTION_STATE).
     */
    @Transactional
    public Dispute raise(UUID contributionId, Caller caller, String reason) {
        UUID person = caller.personId();
        Contribution c = access.visible(contributionId, caller);
        boolean member = projects.membership(c.projectId(), person).filter(ProjectMembership::active).isPresent();
        boolean verifier = attestations.active(c.id()).filter(a -> a.verifierId().equals(person)).isPresent();
        if (!member && !verifier && !caller.hasRole(Caller.MODERATOR)) {
            throw Errors.forbidden(SharedErrorCodes.FORBIDDEN,
                    "Project members, the verifier and moderators can dispute a contribution");
        }
        if (disputes.open(c.id()).isPresent()) {
            throw Errors.conflict(ContributionErrors.DISPUTE_EXISTS, "This contribution is already disputed");
        }
        c.dispute();
        Dispute d = Dispute.open(Ids.newId(), c.id(), person, reason.strip(), OffsetDateTime.now(clock));
        disputes.add(d);
        contributions.save(c);
        summaries.evictAfterCommit(c.contributorId());
        outbox.publish(ContributionEvents.DISPUTED, c.id(), new ContributionEvents.ContributionDisputed(c.id(),
                c.contributorId(), c.projectId(), d.id(), person));
        return d;
    }

    /** DisputeResolved, inside the inbox's transaction. A dispute already resolved is left as it is. */
    public void resolved(UUID disputeId, UUID caseId, boolean upheld) {
        Dispute d = disputes.findDispute(disputeId).orElse(null);
        if (d == null || !d.isOpen()) {
            LOG.debugf("Dispute %s is unknown or already resolved", disputeId);
            return;
        }
        Dispute outcome = d.resolved(upheld, caseId, OffsetDateTime.now(clock));
        disputes.update(outcome);
        Contribution c = contributions.findById(d.contributionId()).orElseThrow();
        if (c.disputeResolved(upheld, contributions.evidence(c.id()))) {
            contributions.save(c);
            summaries.evictAfterCommit(c.contributorId());
        }
        outbox.publish(ContributionEvents.DISPUTE_RESOLVED, c.id(), new ContributionEvents.ContributionDisputeResolved(
                c.id(), c.contributorId(), d.id(), outcome.status(), c.status()));
    }
}
