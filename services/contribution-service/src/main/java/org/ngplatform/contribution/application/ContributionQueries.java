package org.ngplatform.contribution.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.contribution.application.Views.ContributionView;
import org.ngplatform.contribution.application.Views.QueueItem;
import org.ngplatform.contribution.application.port.Caller;
import org.ngplatform.contribution.application.port.ContributionRepository;
import org.ngplatform.contribution.application.port.Cursors;
import org.ngplatform.contribution.application.port.Page;
import org.ngplatform.contribution.application.port.ProjectDirectory;
import org.ngplatform.contribution.domain.Contribution;
import org.ngplatform.contribution.domain.ContributionStatus;
import org.ngplatform.contribution.domain.ContributionVersion;
import org.ngplatform.contribution.domain.ProjectMembership;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.SharedErrorCodes;

import java.util.Map;
import java.util.UUID;

/** Lists of contributions: the contributor's own, a project's, and a person's public record (LLD 23.3). */
@ApplicationScoped
public class ContributionQueries {

    private final ContributionRepository contributions;
    private final ProjectDirectory projects;
    private final ContributionAccess access;
    private final ContributionViews views;

    @Inject
    public ContributionQueries(ContributionRepository contributions, ProjectDirectory projects,
                               ContributionAccess access, ContributionViews views) {
        this.contributions = contributions;
        this.projects = projects;
        this.access = access;
        this.views = views;
    }

    /** x-protection signed-in: the caller's own records. */
    @Transactional
    public Page<ContributionView> mine(Caller caller, ContributionStatus status, UUID projectId, String cursor,
                                       Integer limit) {
        UUID person = caller.personId();
        int max = Cursors.limit(limit);
        return views.of(Cursors.page(contributions.listByContributor(person, status, projectId,
                Cursors.decode(cursor), max + 1), max, Contribution::id), caller);
    }

    /**
     * x-protection project-role OWNER, MAINTAINER or MEMBER: verifiers see every record, other members all but
     * the PRIVATE records of others.
     */
    @Transactional
    public Page<ContributionView> forProject(UUID projectId, Caller caller, ContributionStatus status,
                                             String cursor, Integer limit) {
        UUID person = caller.personIdOrNull();
        ProjectMembership member = (person == null ? java.util.Optional.<ProjectMembership>empty()
                : projects.membership(projectId, person)).filter(ProjectMembership::active)
                .orElseThrow(() -> Errors.forbidden(SharedErrorCodes.FORBIDDEN, "Project role required"));
        int max = Cursors.limit(limit);
        UUID viewer = member.verifies() ? null : person;
        return views.of(Cursors.page(contributions.listByProject(projectId, status, viewer, Cursors.decode(cursor),
                max + 1), max, Contribution::id), caller);
    }

    /**
     * x-protection public: VERIFIED records with visibility PUBLIC; recruiters also see RECRUITERS when the person
     * consented. The caller is null for anonymous visitors.
     */
    @Transactional
    public Page<ContributionView> publicFor(UUID personId, Caller caller, String cursor, Integer limit) {
        int max = Cursors.limit(limit);
        return views.of(Cursors.page(contributions.listVisible(personId, ContributionStatus.VERIFIED,
                access.publicVisibilities(personId, caller), Cursors.decode(cursor), max + 1), max,
                Contribution::id), null);
    }

    /**
     * x-protection signed-in, eligible verifiers: SUBMITTED records of projects the caller owns or maintains,
     * other than the caller's own. Whether the caller is eligible for a particular record (skill level, shared
     * organisations, funders, quota) is checked when deciding.
     */
    @Transactional
    public Page<QueueItem> attestationQueue(Caller caller, String cursor, Integer limit) {
        UUID person = caller.personId();
        int max = Cursors.limit(limit);
        Page<Contribution> page = Cursors.page(contributions.awaitingDecision(person, Cursors.decode(cursor),
                max + 1), max, Contribution::id);
        Map<UUID, ContributionVersion> versions = contributions.currentVersions(page.items());
        return page.map(c -> new QueueItem(c, versions.get(c.id())));
    }
}
