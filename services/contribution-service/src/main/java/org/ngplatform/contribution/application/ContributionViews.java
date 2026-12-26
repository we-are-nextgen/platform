package org.ngplatform.contribution.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.contribution.application.Views.ContributionView;
import org.ngplatform.contribution.application.port.AttestationRepository;
import org.ngplatform.contribution.application.port.Caller;
import org.ngplatform.contribution.application.port.ContributionRepository;
import org.ngplatform.contribution.application.port.IntegrityFlagRepository;
import org.ngplatform.contribution.application.port.Page;
import org.ngplatform.contribution.application.port.ProjectDirectory;
import org.ngplatform.contribution.domain.Attestation;
import org.ngplatform.contribution.domain.Contribution;
import org.ngplatform.contribution.domain.ContributionVersion;
import org.ngplatform.contribution.domain.Evidence;
import org.ngplatform.contribution.domain.IntegrityFlag;
import org.ngplatform.contribution.domain.ProjectMembership;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Builds the views the API returns: current version, evidence, active attestation and open integrity flags.
 * Staff see flags with their detail; the project's owner and maintainers see the flags without detail; nobody
 * else sees them.
 */
@ApplicationScoped
public class ContributionViews {

    private final ContributionRepository contributions;
    private final AttestationRepository attestations;
    private final IntegrityFlagRepository flags;
    private final ProjectDirectory projects;

    @Inject
    public ContributionViews(ContributionRepository contributions, AttestationRepository attestations,
                             IntegrityFlagRepository flags, ProjectDirectory projects) {
        this.contributions = contributions;
        this.attestations = attestations;
        this.flags = flags;
        this.projects = projects;
    }

    public ContributionView of(Contribution c, Caller caller) {
        ContributionVersion current = contributions.findVersion(c.id(), c.currentVersion()).orElseThrow();
        List<IntegrityFlag> open = flagsFor(c, caller)
                ? flags.open(List.of(c.id())).getOrDefault(c.id(), List.of()) : List.of();
        return new ContributionView(c, current, contributions.evidence(c.id()),
                attestations.active(c.id()).orElse(null), shown(open, caller));
    }

    public Page<ContributionView> of(Page<Contribution> page, Caller caller) {
        List<UUID> ids = page.items().stream().map(Contribution::id).toList();
        Map<UUID, ContributionVersion> versions = contributions.currentVersions(page.items());
        Map<UUID, List<Evidence>> evidence = contributions.evidence(ids);
        Map<UUID, Attestation> active = attestations.active(ids);
        Map<UUID, List<IntegrityFlag>> open = flags.open(ids);
        return page.map(c -> new ContributionView(c, versions.get(c.id()), evidence.getOrDefault(c.id(), List.of()),
                active.get(c.id()), flagsFor(c, caller) ? shown(open.getOrDefault(c.id(), List.of()), caller)
                : List.of()));
    }

    private boolean flagsFor(Contribution c, Caller caller) {
        if (caller == null) {
            return false;
        }
        if (caller.isStaff()) {
            return true;
        }
        UUID person = caller.personIdOrNull();
        return person != null && projects.membership(c.projectId(), person).filter(ProjectMembership::verifies)
                .isPresent();
    }

    private static List<IntegrityFlag> shown(List<IntegrityFlag> open, Caller caller) {
        return caller != null && caller.isStaff() ? open : open.stream().map(IntegrityFlag::withoutDetail).toList();
    }
}
