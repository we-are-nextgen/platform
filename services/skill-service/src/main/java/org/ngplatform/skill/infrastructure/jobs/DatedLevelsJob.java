package org.ngplatform.skill.infrastructure.jobs;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;
import org.ngplatform.skill.application.LevelService;
import org.ngplatform.skill.application.SkillConfig;

/** Marks levels with no new evidence for skill.levels.dated-after as dated (LLD 23.4), in batches. */
@ApplicationScoped
public class DatedLevelsJob {

    private static final Logger LOG = Logger.getLogger(DatedLevelsJob.class);

    private final LevelService levels;
    private final int batch;

    @Inject
    public DatedLevelsJob(LevelService levels, SkillConfig config) {
        this.levels = levels;
        this.batch = config.jobs().dated().batch();
    }

    @Scheduled(cron = "${skill.jobs.dated.cron}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void run() {
        int total = 0;
        int n;
        do {
            n = levels.markDated(batch);
            total += n;
        } while (n == batch);
        if (total > 0) {
            LOG.infof("%d skill levels are now dated", total);
        }
    }
}
