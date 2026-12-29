package org.ngplatform.contribution.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;
import org.ngplatform.contribution.application.events.ContributionEvents;
import org.ngplatform.contribution.application.port.ContributionRepository;
import org.ngplatform.contribution.application.port.IntegrityFlagRepository;
import org.ngplatform.contribution.application.port.LinkedAccounts;
import org.ngplatform.contribution.domain.Contribution;
import org.ngplatform.contribution.domain.Evidence;
import org.ngplatform.contribution.domain.IntegrityFlag;
import org.ngplatform.contribution.domain.IntegrityFlagKind;
import org.ngplatform.contribution.domain.RepositoryFact;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Account binding (LLD 23.3): repository evidence counts only when its author is one of the contributor's linked
 * accounts, compared on the numeric account ID. A match makes the item machine-verified, and a record whose
 * repository items are all machine-verified reaches level 1 (ContributionMachineVerified). A mismatch keeps the
 * item, unverified, and raises an ACCOUNT_MISMATCH flag for moderators. Runs inside the inbox's transaction.
 */
@ApplicationScoped
public class EvidenceVerification {

    private static final Logger LOG = Logger.getLogger(EvidenceVerification.class);

    private final ContributionRepository contributions;
    private final IntegrityFlagRepository flags;
    private final LinkedAccounts linkedAccounts;
    private final Outbox outbox;
    private final Clock clock;

    @Inject
    public EvidenceVerification(ContributionRepository contributions, IntegrityFlagRepository flags,
                                LinkedAccounts linkedAccounts,
                                @PlatformModule("contribution") Outbox outbox, Clock clock) {
        this.contributions = contributions;
        this.flags = flags;
        this.linkedAccounts = linkedAccounts;
        this.outbox = outbox;
        this.clock = clock;
    }

    /**
     * RepositoryEvidenceFetched. With an evidence ID (a fetch this service asked for) that item; without one (a
     * webhook) every item naming the same repository item. A fact counts only for contributions of the project the
     * repository is linked to. {@code unavailableReason} set: the item could not be read, and only the reason is
     * recorded.
     */
    public void fetched(UUID evidenceId, UUID linkedRepositoryId, String externalId, UUID projectId,
                        String unavailableReason, RepositoryFact fact) {
        List<Evidence> items = evidenceId != null
                ? contributions.findEvidence(evidenceId).stream().toList()
                : contributions.evidenceFor(linkedRepositoryId, externalId);
        if (items.isEmpty()) {
            LOG.debugf("No evidence for %s in repository %s", externalId, linkedRepositoryId);
        }
        for (Evidence item : items) {
            Contribution c = contributions.findById(item.contributionId()).orElseThrow();
            if (!c.projectId().equals(projectId)) {
                // the repository is linked to another project than the contribution's: the fact says nothing here
                LOG.warnf("Fact for evidence %s names project %s, not the contribution's %s; ignored", item.id(),
                        projectId, c.projectId());
            } else if (unavailableReason != null) {
                contributions.updateEvidence(item.unavailable(unavailableReason));
            } else {
                verify(c, item, fact);
            }
        }
    }

    private void verify(Contribution c, Evidence item, RepositoryFact fact) {
        Set<Long> accounts = fact.authorKnown() ? linkedAccounts.accountIds(c.contributorId()) : Set.of();
        boolean matched = fact.matches(accounts);
        contributions.updateEvidence(item.fetched(fact, matched));
        boolean firstMismatch = fact.authorKnown() && !matched && (item.fetchedAt() == null || item.machineVerified());
        if (firstMismatch) {
            raiseMismatch(c, item);
        }
        if (c.checkMachineVerified(contributions.evidence(c.id()))) {
            contributions.save(c);
            outbox.publish(ContributionEvents.MACHINE_VERIFIED, c.id(),
                    new ContributionEvents.ContributionMachineVerified(c.id(), c.contributorId(), c.projectId()));
        }
    }

    private void raiseMismatch(Contribution c, Evidence item) {
        IntegrityFlag flag = IntegrityFlag.raise(Ids.newId(), c.id(), IntegrityFlagKind.ACCOUNT_MISMATCH,
                Map.of("evidenceId", item.id().toString()), OffsetDateTime.now(clock));
        flags.add(flag);
        outbox.publish(ContributionEvents.INTEGRITY_FLAG_RAISED, c.id(), new ContributionEvents.IntegrityFlagRaised(
                flag.id(), c.id(), c.contributorId(), flag.kind(), null));
    }
}
