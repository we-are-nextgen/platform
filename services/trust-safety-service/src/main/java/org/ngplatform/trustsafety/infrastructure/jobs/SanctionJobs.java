package org.ngplatform.trustsafety.infrastructure.jobs;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.trustsafety.application.SanctionService;

/** Ends sanctions whose until date passed (trust-safety.jobs.cron). */
@ApplicationScoped
public class SanctionJobs {

    private final SanctionService sanctions;

    @Inject
    public SanctionJobs(SanctionService sanctions) {
        this.sanctions = sanctions;
    }

    @Scheduled(cron = "{trust-safety.jobs.cron}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void expire() {
        sanctions.expireDue();
    }
}
