package org.ngplatform.repo.infrastructure.jobs;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.repo.application.LinkingService;

/** Unlinks the repositories of long-closed projects on the schedule in configuration (LLD 23.5). */
@ApplicationScoped
public class LinkingJobs {

    private final LinkingService linking;

    @Inject
    public LinkingJobs(LinkingService linking) {
        this.linking = linking;
    }

    @Scheduled(cron = "${repo.linking.closed-project-cron}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void unlinkClosedProjects() {
        linking.unlinkClosedProjects();
    }
}
