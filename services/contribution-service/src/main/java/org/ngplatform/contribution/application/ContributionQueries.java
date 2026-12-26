package org.ngplatform.contribution.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.contribution.application.Views.ContributionView;
import org.ngplatform.contribution.application.port.Caller;
import org.ngplatform.contribution.application.port.ContributionRepository;
import org.ngplatform.contribution.application.port.Cursors;
import org.ngplatform.contribution.application.port.Page;
import org.ngplatform.contribution.application.port.ProjectDirectory;
import org.ngplatform.contribution.domain.Contribution;
import org.ngplatform.contribution.domain.ContributionStatus;
import org.ngplatform.contribution.domain.ContributionVersion;
import org.ngplatform.contribution.domain.Evidence;
import org.ngplatform.contribution.domain.ProjectMembership;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.SharedErrorCodes;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Lists of contributions: the contributor's own, a project's, and a person's public record (LLD 23.3). */
@ApplicationScoped
public class ContributionQueries {

    private final ContributionRepository contributions;
    private final ProjectDirectory projects;
    private final ContributionAccess access;

    @Inject
    public ContributionQueries(ContributionRepository contributions, ProjectDirectory projects,
                               ContributionAccess access) {
        this.contributions = contributions;
        this.projects = projects;
        this.access = access;
    }

    /** x-protection signed-in: the caller's own records. */
    @Transactional
    public Page<ContributionView> mine(Caller caller, ContributionStatus status, UUID projectId, String cursor,
                                       Integer limit) {
        UUID person = caller.personId();
        int max = Cursors.limit(limit);
        return views(Cursors.page(contributions.listByContributor(person, status, projectId, Cursors.decode(cursor),
                max + 1), max, Contribution::id));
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
        return views(Cursors.page(contributions.listByProject(projectId, status, viewer, Cursors.decode(cursor),
                max + 1), max, Contribution::id));
    }

    /**
     * x-protection public: VERIFIED records with visibility PUBLIC; recruiters also see RECRUITERS when the person
     * consented. The caller is null for anonymous visitors.
     */
    @Transactional
    public Page<ContributionView> publicFor(UUID personId, Caller caller, String cursor, Integer limit) {
        int max = Cursors.limit(limit);
        return views(Cursors.page(contributions.listVisible(personId, ContributionStatus.VERIFIED,
                access.publicVisibilities(personId, caller), Cursors.decode(cursor), max + 1), max,
                Contribution::id));
    }

    private Page<ContributionView> views(Page<Contribution> page) {
        Map<UUID, ContributionVersion> versions = contributions.currentVersions(page.items());
        Map<UUID, List<Evidence>> evidence = contributions.evidence(page.items().stream().map(Contribution::id).toList());
        return page.map(c -> new ContributionView(c, versions.get(c.id()), evidence.getOrDefault(c.id(), List.of())));
    }
}
