package org.ngplatform.repo.infrastructure.jobs;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.repo.application.EvidenceFetching;

/** Reads waiting evidence fetches and deletes finished ones on the schedules in configuration (LLD 23.5). */
@ApplicationScoped
public class EvidenceJobs {

    private final EvidenceFetching fetching;

    @Inject
    public EvidenceJobs(EvidenceFetching fetching) {
        this.fetching = fetching;
    }

    @Scheduled(every = "${repo.evidence.process-interval}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void process() {
        fetching.processDue();
    }

    @Scheduled(cron = "${repo.evidence.cleanup-cron}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void deleteFinished() {
        fetching.deleteFinished();
    }
}
