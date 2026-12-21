package org.ngplatform.project.application;

import io.quarkus.cache.CacheInvalidateAll;
import io.quarkus.cache.CacheKey;
import io.quarkus.cache.CacheResult;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.FieldError;
import org.ngplatform.project.application.Views.SummaryPage;
import org.ngplatform.project.application.port.Cursors;
import org.ngplatform.project.application.port.Page;
import org.ngplatform.project.application.port.ProjectRepository;
import org.ngplatform.project.domain.Project;
import org.ngplatform.project.domain.ProjectStatus;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Project search and lists; public searches are cached in project.public-listing (Redis, LLD 13 and 23.2). */
@ApplicationScoped
public class ProjectQueries {

    public static final String PUBLIC_LISTING = "project.public-listing";

    private final ProjectRepository projects;
    private final Summaries summaries;

    /** This bean through its proxy, so the cache interceptor runs for {@link #listing}. */
    @Inject
    ProjectQueries self;

    @Inject
    public ProjectQueries(ProjectRepository projects, Summaries summaries) {
        this.projects = projects;
        this.summaries = summaries;
    }

    /** States the public search accepts (contract: OPEN, the default, or IN_PROGRESS). */
    static final Set<ProjectStatus> SEARCHABLE = Set.of(ProjectStatus.OPEN, ProjectStatus.IN_PROGRESS);

    /** Anyone: OPEN projects by default, or IN_PROGRESS ones; text in title or summary, any of the skills. */
    public SummaryPage search(String q, UUID domainId, List<UUID> skillIds, String status, String cursor,
                              Integer limit) {
        ProjectStatus wanted = ProjectStatus.OPEN;
        if (status != null) {
            wanted = SEARCHABLE.stream().filter(s -> s.name().equals(status)).findFirst().orElseThrow(() ->
                    Errors.validation(List.of(new FieldError("status", "INVALID", "Use OPEN or IN_PROGRESS"))));
        }
        int max = Cursors.limit(limit);
        String text = q == null || q.isBlank() ? null : q.trim().toLowerCase(java.util.Locale.ROOT);
        List<UUID> skills = skillIds == null || skillIds.isEmpty() ? null : skillIds.stream().distinct().sorted().toList();
        UUID after = Cursors.decode(cursor);
        String key = String.join("|", String.valueOf(text), String.valueOf(domainId), String.valueOf(skills),
                wanted.name(), String.valueOf(after), String.valueOf(max));
        return self.listing(key, text, domainId, skills, wanted, after, max);
    }

    /** The cached part; the key holds every argument after normalising. */
    // Its own transaction: on a cache miss Quarkus may run this on another thread, and joining the caller's
    // transaction from there makes the caller's commit fail now and then.
    @CacheResult(cacheName = PUBLIC_LISTING)
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public SummaryPage listing(@CacheKey String key, String text, UUID domainId, List<UUID> skills,
                               ProjectStatus status, UUID after, int max) {
        List<Project> rows = projects.search(text, domainId, skills, Set.of(status), after, max + 1);
        Page<Project> page = Cursors.page(rows, max, Project::id);
        return new SummaryPage(summaries.of(page.items()), page.nextCursor());
    }

    /** Clears the public listing after a state change (ProjectStateChanged). */
    @CacheInvalidateAll(cacheName = PUBLIC_LISTING)
    public void evictListings() {
        // the annotation does the work
    }

    @Transactional
    public SummaryPage listForMember(UUID personId, ProjectStatus status, String cursor, Integer limit) {
        int max = Cursors.limit(limit);
        Page<Project> page = Cursors.page(projects.listForMember(personId, status, Cursors.decode(cursor), max + 1),
                max, Project::id);
        return new SummaryPage(summaries.of(page.items()), page.nextCursor());
    }
}
