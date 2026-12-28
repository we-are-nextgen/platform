package org.ngplatform.repo.application;

import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;
import org.ngplatform.platform.errors.PlatformException;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.repo.application.events.RepoEvents;
import org.ngplatform.repo.application.port.EvidenceFetches;
import org.ngplatform.repo.application.port.EvidenceFetches.Job;
import org.ngplatform.repo.application.port.EvidenceRecords;
import org.ngplatform.repo.application.port.GitHub;
import org.ngplatform.repo.application.port.InstallationRepository;
import org.ngplatform.repo.application.port.LinkedRepositories;
import org.ngplatform.repo.domain.EvidenceFact;
import org.ngplatform.repo.domain.EvidenceKind;
import org.ngplatform.repo.domain.EvidenceReference;
import org.ngplatform.repo.domain.FetchRules;
import org.ngplatform.repo.domain.Installation;
import org.ngplatform.repo.domain.InstallationStatus;
import org.ngplatform.repo.domain.LinkedRepository;
import org.ngplatform.repo.domain.RepositoryItem;
import org.ngplatform.repo.domain.UnavailableReason;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Evidence fetching (LLD 23.5). Requests come from contribution events, the internal endpoint and webhooks; each
 * becomes a waiting fetch, so answering them never waits for GitHub. A scheduled job reads the items through the
 * installation token, outside any database transaction, keeps the fact and publishes RepositoryEvidenceFetched.
 * <ul>
 * <li>A requested fetch always answers, with the fact or with UNAVAILABLE and the reason.</li>
 * <li>A webhook fetch answers only when the item changed since it was last read, and never with UNAVAILABLE.</li>
 * <li>A rate limit waits for the time GitHub gives and is not counted as a failed attempt; GitHub being down is
 * tried again with longer waits. A requested fetch given up after the configured attempts answers UNAVAILABLE with
 * PROVIDER_UNAVAILABLE.</li>
 * <li>When GitHub no longer shows a LINKED repository to its installation, the link becomes ACCESS_LOST too.</li>
 * </ul>
 */
@ApplicationScoped
public class EvidenceFetching {

    private static final Logger LOG = Logger.getLogger(EvidenceFetching.class);
    private static final int MAX_ERROR_LENGTH = 500;

    private final EvidenceFetches fetches;
    private final EvidenceRecords records;
    private final LinkedRepositories repositories;
    private final InstallationRepository installations;
    private final GitHub gitHub;
    private final LinkingService linking;
    private final Outbox outbox;
    private final RepoConfig config;
    private final Clock clock = Clock.systemUTC();

    @Inject
    public EvidenceFetching(EvidenceFetches fetches, EvidenceRecords records, LinkedRepositories repositories,
                            InstallationRepository installations, GitHub gitHub, LinkingService linking,
                            @PlatformModule("repo") Outbox outbox, RepoConfig config) {
        this.fetches = fetches;
        this.records = records;
        this.repositories = repositories;
        this.installations = installations;
        this.gitHub = gitHub;
        this.linking = linking;
        this.outbox = outbox;
        this.config = config;
    }

    /** One repository item a contribution asks for. */
    public record Requested(UUID evidenceId, EvidenceKind kind, String externalRef, UUID linkedRepositoryId) {
    }

    // ---- requests

    /**
     * ContributionSubmitted, ContributionEvidenceAdded and {@code POST /internal/v1/evidence/fetch}; runs in the
     * caller's transaction, or its own. {@code projectId} is the contribution's project, or null when the caller did
     * not say.
     */
    @Transactional
    public void request(UUID contributionId, UUID projectId, List<Requested> items) {
        OffsetDateTime now = now();
        for (Requested item : items) {
            fetches.request(new Job(Ids.newId(), contributionId, item.evidenceId(), projectId,
                    item.linkedRepositoryId(), item.kind(), item.externalRef() == null ? "" : item.externalRef(), 0,
                    0), now);
        }
    }

    /**
     * A webhook about an item of a repository: read it again if the repository is linked through this installation.
     * Runs in the webhook's transaction; true when the repository is linked.
     */
    public boolean fromWebhook(long externalInstallationId, long externalRepoId, EvidenceKind kind,
                               List<String> externalIds) {
        Optional<LinkedRepository> linked = repositories.findLinked(externalRepoId)
                .filter(r -> installations.findById(r.installationId())
                        .map(i -> i.externalInstallationId() == externalInstallationId).orElse(false));
        if (linked.isEmpty()) {
            return false;
        }
        LinkedRepository r = linked.get();
        OffsetDateTime now = now();
        externalIds.stream().distinct().forEach(ref -> fetches.request(
                new Job(Ids.newId(), null, null, r.projectId(), r.id(), kind, ref, 0, 0), now));
        return true;
    }

    // ---- processing

    /** Reads the fetches that are due; returns how many were looked at. */
    public int processDue() {
        List<UUID> due = QuarkusTransaction.requiringNew()
                .call(() -> fetches.due(now(), config.evidence().batchSize()));
        due.forEach(this::processOne);
        return due.size();
    }

    /** Deletes finished fetches older than the retention period. */
    public int deleteFinished() {
        return QuarkusTransaction.requiringNew().call(() -> fetches.deleteFinishedBefore(
                now().minus(config.evidence().finishedRetention())));
    }

    /** What one fetch needs, read in one short transaction. */
    private record Work(Job job, LinkedRepository repository, UUID projectId, Installation installation,
                        Optional<EvidenceReference> reference, Optional<UnavailableReason> blocked) {

        String externalId() {
            return reference.map(EvidenceReference::externalId).orElse(job.externalRef());
        }
    }

    private void processOne(UUID id) {
        OffsetDateTime claimedAt = now();
        Optional<Work> claimed = QuarkusTransaction.requiringNew().call(() -> fetches
                .claim(id, claimedAt, claimedAt.plus(config.evidence().lease())).map(this::prepare));
        if (claimed.isEmpty()) {
            return;
        }
        Work work = claimed.get();
        EvidenceFact fact;
        try {
            fact = work.blocked().isPresent()
                    ? EvidenceFact.unavailable(work.job().kind(), work.externalId(), work.blocked().get(),
                    repositoryUrl(work.repository()))
                    : read(work);
        } catch (PlatformException e) {
            if (e.status() == 429 && e.retryAfterSeconds() != null) {
                Duration wait = Duration.ofSeconds(e.retryAfterSeconds());
                QuarkusTransaction.requiringNew().run(() -> fetches.retryAt(id, work.job().version(),
                        work.job().attempts(), e.code(), now().plus(wait)));
            } else {
                attemptFailed(work, e);
            }
            return;
        } catch (RuntimeException e) {
            attemptFailed(work, e);
            return;
        }
        QuarkusTransaction.requiringNew().run(() -> finish(work, fact));
    }

    private Work prepare(Job job) {
        LinkedRepository repository = repositories.findById(job.linkedRepositoryId()).orElse(null);
        UUID expected = job.projectId() != null ? job.projectId()
                : job.contributionId() == null ? null
                : fetches.projectOfContribution(job.contributionId()).orElse(null);
        Installation installation = repository == null ? null
                : installations.findById(repository.installationId()).orElse(null);
        InstallationStatus status = installation == null ? null : installation.status();
        Optional<EvidenceReference> reference = EvidenceReference.parse(job.kind(), job.externalRef());
        UUID project = expected != null ? expected : repository == null ? null : repository.projectId();
        return new Work(job, repository, project, installation, reference,
                FetchRules.blocked(repository, expected, status, reference));
    }

    /** Asks GitHub; called outside any transaction. */
    private EvidenceFact read(Work work) {
        long installation = work.installation().externalInstallationId();
        long repository = work.repository().externalRepoId();
        EvidenceReference reference = work.reference().orElseThrow();
        Optional<RepositoryItem> item = gitHub.item(installation, repository, reference);
        if (item.isPresent()) {
            return EvidenceFact.read(reference.kind(), reference.externalId(), item.get());
        }
        // GitHub answers not found both for a missing item and for a repository it no longer shows the installation
        UnavailableReason reason = gitHub.repository(installation, repository).isPresent()
                ? UnavailableReason.NOT_FOUND : UnavailableReason.ACCESS_LOST;
        return EvidenceFact.unavailable(reference.kind(), reference.externalId(), reason,
                repositoryUrl(work.repository()));
    }

    private void finish(Work work, EvidenceFact fact) {
        Job job = work.job();
        OffsetDateTime fetchedAt = now();
        boolean publish = job.requested();
        if (fact.available()) {
            UUID repository = work.repository().id();
            publish |= !records.contentHash(repository, fact).map(fact.contentHash()::equals).orElse(false);
            records.save(repository, fact, fetchedAt);
        }
        if (work.blocked().isEmpty() && fact.unavailableReason() == UnavailableReason.ACCESS_LOST) {
            // GitHub no longer shows the linked repository to its installation (decided 2026-12-28)
            linking.accessLost(work.installation().externalInstallationId(),
                    List.of(work.repository().externalRepoId()));
        }
        if (publish && (job.requested() || fact.available())) {
            publish(work, fact, fetchedAt);
        }
        fetches.done(job.id(), job.version(), fetchedAt);
    }

    private void publish(Work work, EvidenceFact fact, OffsetDateTime fetchedAt) {
        Job job = work.job();
        if (work.projectId() == null) {
            // the repository is unknown and no contribution event named the project: nothing to address
            LOG.warnf("Evidence %s names no known repository or project; no fact is published", job.evidenceId());
            return;
        }
        UUID subject = job.requested() ? job.evidenceId() : job.linkedRepositoryId();
        outbox.publish(RepoEvents.EVIDENCE_FETCHED, subject, RepoEvents.RepositoryEvidenceFetched.of(
                job.contributionId(), job.evidenceId(), job.linkedRepositoryId(), work.projectId(), fact, fetchedAt));
    }

    private void attemptFailed(Work work, RuntimeException e) {
        Job job = work.job();
        int attempts = job.attempts() + 1;
        String error = truncate(e instanceof PlatformException p ? p.code() : e.getClass().getSimpleName() + ": "
                + e.getMessage());
        if (attempts >= config.evidence().maxAttempts()) {
            LOG.errorf("Giving up evidence fetch %s after %d attempts: %s", job.id(), attempts, error);
            QuarkusTransaction.requiringNew().run(() -> {
                OffsetDateTime now = now();
                if (job.requested()) {
                    // the contributor sees why the item was not checked (decided 2026-12-28)
                    publish(work, EvidenceFact.unavailable(job.kind(), work.externalId(),
                            UnavailableReason.PROVIDER_UNAVAILABLE, repositoryUrl(work.repository())), now);
                }
                fetches.failed(job.id(), job.version(), attempts, error, now);
            });
        } else {
            LOG.warnf("Evidence fetch %s failed (attempt %d): %s", job.id(), attempts, error);
            QuarkusTransaction.requiringNew().run(() -> fetches.retryAt(job.id(), job.version(), attempts, error,
                    now().plus(config.evidence().retryDelay().multipliedBy(attempts))));
        }
    }

    private String repositoryUrl(LinkedRepository repository) {
        if (repository == null) {
            return null;
        }
        String base = config.github().webUrl();
        return (base.endsWith("/") ? base : base + "/") + repository.fullName();
    }

    private static String truncate(String s) {
        return s.length() <= MAX_ERROR_LENGTH ? s : s.substring(0, MAX_ERROR_LENGTH);
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }
}
