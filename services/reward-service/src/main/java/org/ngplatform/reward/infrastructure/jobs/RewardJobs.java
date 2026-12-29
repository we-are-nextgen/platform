package org.ngplatform.reward.infrastructure.jobs;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;
import org.ngplatform.reward.application.RewardLifecycle;

/** Fulfilment and expiry by time (LLD 23.6), on cron reward.jobs.cron, a batch at a time. */
@ApplicationScoped
public class RewardJobs {

    private static final Logger LOG = Logger.getLogger(RewardJobs.class);

    private final RewardLifecycle lifecycle;

    @Inject
    public RewardJobs(RewardLifecycle lifecycle) {
        this.lifecycle = lifecycle;
    }

    @Scheduled(cron = "${reward.jobs.cron}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void run() {
        int fulfilled = lifecycle.fulfilDue();
        int expired = lifecycle.expireUnclaimed();
        if (fulfilled + expired > 0) {
            LOG.infof("Rewards: %d fulfilled after the fulfilment period, %d expired unclaimed", fulfilled, expired);
        }
    }
}
