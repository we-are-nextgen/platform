package org.ngplatform.repo.infrastructure.jobs;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.repo.application.WebhookProcessor;

/** Runs the webhook processor and the payload clean-up on the schedule in configuration. */
@ApplicationScoped
public class WebhookJobs {

    private final WebhookProcessor processor;

    @Inject
    public WebhookJobs(WebhookProcessor processor) {
        this.processor = processor;
    }

    @Scheduled(every = "${repo.webhooks.process-interval}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void process() {
        processor.processDue();
    }

    @Scheduled(cron = "${repo.webhooks.cleanup-cron}")
    void dropOldPayloads() {
        processor.dropOldPayloads();
    }
}
