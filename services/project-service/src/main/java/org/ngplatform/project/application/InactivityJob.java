package org.ngplatform.project.application;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;
import org.ngplatform.project.application.port.ProjectRepository;
import org.ngplatform.project.domain.Project;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Inactivity abandonment (LLD 23.2, D40 defaults): projects quiet for project.inactivity-warning (45 days) are
 * marked as warned; warned projects quiet for project.inactivity-abandon (60 days) become ABANDONED. Each
 * project is handled in its own transaction so one failure does not stop the run.
 */
@ApplicationScoped
public class InactivityJob {

    private static final Logger LOG = Logger.getLogger(InactivityJob.class);
    static final String NO_REASON = "No activity for %d days";

    private final ProjectRepository projects;
    private final LifecycleService lifecycle;
    private final ProjectConfig config;
    private final Clock clock;

    @Inject
    public InactivityJob(ProjectRepository projects, LifecycleService lifecycle, ProjectConfig config, Clock clock) {
        this.projects = projects;
        this.lifecycle = lifecycle;
        this.config = config;
        this.clock = clock;
    }

    @Scheduled(cron = "${project.inactivity-cron:0 17 3 * * ?}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void scheduled() {
        run();
    }

    /** One pass; returns the number of projects warned and abandoned. */
    public int run() {
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<UUID> quiet = QuarkusTransaction.requiringNew().call(() ->
                projects.listQuietSince(Project.ABANDONABLE, now.minus(config.inactivityWarning()),
                        config.inactivityBatch()).stream().map(Project::id).toList());
        int handled = 0;
        for (UUID id : quiet) {
            try {
                if (QuarkusTransaction.requiringNew().call(() -> handle(id, now))) {
                    handled++;
                }
            } catch (RuntimeException e) {
                LOG.warnf(e, "Inactivity check failed for project %s", id);
            }
        }
        return handled;
    }

    private boolean handle(UUID id, OffsetDateTime now) {
        Project p = projects.findById(id).orElse(null);
        if (p == null) {
            return false;
        }
        if (p.isInactive(now, config.inactivityAbandon())) {
            long days = config.inactivityAbandon().toDays();
            lifecycle.record(p, p.abandon(NO_REASON.formatted(days)), null);
            return true;
        }
        if (p.needsInactivityWarning(now, config.inactivityWarning())) {
            p.markInactivityWarned(now);
            projects.save(p);
            LOG.infof("Project %s warned for inactivity", id);
            return true;
        }
        return false;
    }
}
