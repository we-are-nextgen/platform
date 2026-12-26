package org.ngplatform.contribution.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.contribution.application.port.Caller;
import org.ngplatform.contribution.application.port.ContributionRepository;
import org.ngplatform.contribution.application.port.PeopleDirectory;
import org.ngplatform.contribution.application.port.ProjectDirectory;
import org.ngplatform.contribution.domain.Contribution;
import org.ngplatform.contribution.domain.ContributionErrors;
import org.ngplatform.contribution.domain.ContributionStatus;
import org.ngplatform.contribution.domain.ProjectMembership;
import org.ngplatform.contribution.domain.Visibility;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.SharedErrorCodes;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Loading contributions and deciding who sees them (LLD 23.3). A record the caller may not see is reported as
 * not found, so its existence is not revealed.
 * <ul>
 * <li>The contributor and staff (moderators, platform admins) see everything.</li>
 * <li>The project's owner and maintainers see every record of the project: they verify.</li>
 * <li>Other active project members see records that are not PRIVATE.</li>
 * <li>Everyone else sees VERIFIED records with visibility PUBLIC; recruiters of vetted organisations also those
 * with visibility RECRUITERS, when the contributor consented to recruiter visibility (ConsentChanged).</li>
 * </ul>
 */
@ApplicationScoped
public class ContributionAccess {

    public static final String RECRUITER_VISIBILITY = "RECRUITER_VISIBILITY";

    private final ContributionRepository contributions;
    private final ProjectDirectory projects;
    private final PeopleDirectory people;

    @Inject
    public ContributionAccess(ContributionRepository contributions, ProjectDirectory projects,
                              PeopleDirectory people) {
        this.contributions = contributions;
        this.projects = projects;
        this.people = people;
    }

    public Contribution load(UUID id) {
        return contributions.findById(id).orElseThrow(() -> notFound(id));
    }

    public Contribution visible(UUID id, Caller caller) {
        Contribution c = load(id);
        if (canSee(c, caller)) {
            return c;
        }
        throw notFound(id);
    }

    /** The contributor's own record: FORBIDDEN for others who may see it, not found for the rest. */
    public Contribution own(UUID id, Caller caller) {
        Contribution c = visible(id, caller);
        if (!c.isContributor(caller.personIdOrNull())) {
            throw Errors.forbidden(SharedErrorCodes.FORBIDDEN, "Only the contributor can change a contribution");
        }
        return c;
    }

    boolean canSee(Contribution c, Caller caller) {
        if (caller == null) {
            return publiclyVisible(c, false);
        }
        UUID person = caller.personIdOrNull();
        if (caller.isStaff() || c.isContributor(person)) {
            return true;
        }
        Optional<ProjectMembership> member = person == null ? Optional.empty()
                : projects.membership(c.projectId(), person).filter(ProjectMembership::active);
        if (member.isPresent()) {
            return member.get().verifies() || c.visibility() != Visibility.PRIVATE;
        }
        return publiclyVisible(c, caller.isRecruiter());
    }

    /** The visibilities of a person's VERIFIED records that this caller may see outside the project. */
    public Set<Visibility> publicVisibilities(UUID personId, Caller caller) {
        if (caller != null && caller.isRecruiter() && people.consented(personId, RECRUITER_VISIBILITY)) {
            return EnumSet.of(Visibility.PUBLIC, Visibility.RECRUITERS);
        }
        return EnumSet.of(Visibility.PUBLIC);
    }

    private boolean publiclyVisible(Contribution c, boolean recruiter) {
        if (c.status() != ContributionStatus.VERIFIED) {
            return false;
        }
        return c.visibility() == Visibility.PUBLIC || (recruiter && c.visibility() == Visibility.RECRUITERS
                && people.consented(c.contributorId(), RECRUITER_VISIBILITY));
    }

    private static RuntimeException notFound(UUID id) {
        return Errors.notFound(ContributionErrors.CONTRIBUTION_NOT_FOUND, "No contribution " + id);
    }
}
