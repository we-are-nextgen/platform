package org.ngplatform.repo.application;

import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.FieldError;
import org.ngplatform.platform.errors.SharedErrorCodes;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.repo.application.events.RepoEvents;
import org.ngplatform.repo.application.port.Caller;
import org.ngplatform.repo.application.port.Cursors;
import org.ngplatform.repo.application.port.GitHub;
import org.ngplatform.repo.application.port.InstallationRepository;
import org.ngplatform.repo.application.port.LinkedAccounts;
import org.ngplatform.repo.application.port.LinkedRepositories;
import org.ngplatform.repo.application.port.Page;
import org.ngplatform.repo.application.port.ReadModels;
import org.ngplatform.repo.domain.Installation;
import org.ngplatform.repo.domain.InstallationStatus;
import org.ngplatform.repo.domain.LinkedRepository;
import org.ngplatform.repo.domain.ProjectRole;
import org.ngplatform.repo.domain.RepoErrors;
import org.ngplatform.repo.domain.RepositoryInfo;
import org.ngplatform.repo.domain.UnlinkReason;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Linking GitHub repositories to projects (LLD 23.5). Calls to GitHub happen outside database transactions, so a
 * slow GitHub never holds a connection or a lock.
 */
@ApplicationScoped
public class LinkingService {

    private static final String PAGE_PREFIX = "page:";

    private final InstallationRepository installations;
    private final LinkedRepositories repositories;
    private final ReadModels readModels;
    private final LinkedAccounts linkedAccounts;
    private final GitHub gitHub;
    private final Outbox outbox;
    private final RepoConfig config;
    private final Clock clock = Clock.systemUTC();

    @Inject
    public LinkingService(InstallationRepository installations, LinkedRepositories repositories,
                          ReadModels readModels, LinkedAccounts linkedAccounts, GitHub gitHub,
                          @PlatformModule("repo") Outbox outbox, RepoConfig config) {
        this.installations = installations;
        this.repositories = repositories;
        this.readModels = readModels;
        this.linkedAccounts = linkedAccounts;
        this.gitHub = gitHub;
        this.outbox = outbox;
        this.config = config;
    }

    /** One available repository and the project it is linked to now, if any. */
    public record Available(RepositoryInfo repository, UUID linkedProjectId) {
    }

    /**
     * {@code GET /installations/{installationId}/repositories} for owners and members of the organisation that
     * claimed the installation. An unclaimed installation answers INSTALLATION_NOT_CLAIMED to its installer and
     * not found to everyone else.
     */
    public Page<Available> available(Caller caller, UUID installationId, String cursor, Integer limit) {
        Installation installation = installations.findById(installationId).orElseThrow(() -> notFound(installationId));
        if (installation.organisationId() == null) {
            Set<Long> accounts = linkedAccounts.accountIds(caller.personId());
            if (installation.installedByAccountId() != null
                    && accounts.contains(installation.installedByAccountId())) {
                throw Errors.conflict(RepoErrors.INSTALLATION_NOT_CLAIMED, "Claim the installation first");
            }
            throw notFound(installationId);
        }
        caller.requireOrgRole(installation.organisationId(), "OWNER", "MEMBER");
        if (installation.status() != InstallationStatus.ACTIVE) {
            return new Page<>(List.of(), null);
        }
        int page = decodePage(cursor);
        int size = Cursors.limit(limit);
        GitHub.RepositoryPage found = gitHub.installationRepositories(installation.externalInstallationId(), page,
                size);
        Map<Long, UUID> linked = found.items().isEmpty() ? Map.of() : repositories.linkedProjects(
                found.items().stream().map(RepositoryInfo::externalRepoId).toList());
        List<Available> items = found.items().stream()
                .map(r -> new Available(r, linked.get(r.externalRepoId()))).toList();
        return new Page<>(items, found.more() ? encodePage(page + 1) : null);
    }

    /**
     * {@code POST /projects/{projectId}/repositories} by the project owner. Linking a repository that is linked to
     * this project already answers with it and publishes nothing.
     */
    public LinkedRepository link(Caller caller, UUID projectId, UUID installationId, long externalRepoId,
                                 boolean publicEvidence) {
        requireProjectRole(caller, projectId, ProjectRole.OWNER);
        UUID organisation = readModels.projectOrganisation(projectId).orElseThrow(() ->
                Errors.forbidden(SharedErrorCodes.FORBIDDEN, "The project is not known yet"));
        Installation installation = installations.findById(installationId).orElseThrow(() -> notFound(installationId));
        if (installation.organisationId() == null) {
            throw Errors.conflict(RepoErrors.INSTALLATION_NOT_CLAIMED,
                    "The installation is not claimed by the project's organisation");
        }
        if (!installation.organisationId().equals(organisation)) {
            throw notFound(installationId);
        }
        if (installation.status() != InstallationStatus.ACTIVE) {
            throw notAccessible(externalRepoId);
        }
        RepositoryInfo info = gitHub.repository(installation.externalInstallationId(), externalRepoId)
                .orElseThrow(() -> notAccessible(externalRepoId));
        return QuarkusTransaction.requiringNew().call(() -> store(projectId, installation, info, publicEvidence));
    }

    private LinkedRepository store(UUID projectId, Installation installation, RepositoryInfo info,
                                   boolean publicEvidence) {
        var linkedNow = repositories.findLinkedForUpdate(info.externalRepoId());
        if (linkedNow.isPresent()) {
            LinkedRepository linked = linkedNow.get();
            if (linked.projectId().equals(projectId)) {
                // linking again changes only whether its evidence is public (decided 2026-12-29); no event, since
                // RepositoryLinked does not carry it
                if (linked.changePublicEvidence(publicEvidence)) {
                    repositories.update(linked);
                }
                return linked;
            }
            throw Errors.conflict(RepoErrors.REPOSITORY_ALREADY_LINKED,
                    "The repository is linked to another project");
        }
        LinkedRepository repository;
        var existing = repositories.findForUpdate(installation.id(), info.externalRepoId());
        if (existing.isPresent()) {
            repository = existing.get();
            repository.relink(projectId, info, publicEvidence);
            repositories.update(repository);
        } else {
            repository = LinkedRepository.link(Ids.newId(), installation.id(), projectId, info, publicEvidence);
            repositories.insert(repository);
        }
        outbox.publish(RepoEvents.REPOSITORY_LINKED, repository.id(), RepoEvents.RepositoryLinked.of(repository));
        return repository;
    }

    /** {@code GET /projects/{projectId}/repositories} for project members: linked and access-lost repositories. */
    @Transactional
    public Page<LinkedRepository> list(Caller caller, UUID projectId, String cursor, Integer limit) {
        requireProjectRole(caller, projectId, ProjectRole.OWNER, ProjectRole.MAINTAINER, ProjectRole.MEMBER);
        int size = Cursors.limit(limit);
        return Cursors.page(repositories.forProject(projectId, Cursors.decode(cursor), size + 1), size,
                LinkedRepository::id);
    }

    /** {@code DELETE /projects/{projectId}/repositories/{repositoryId}} by the project owner. */
    @Transactional
    public void unlink(Caller caller, UUID projectId, UUID repositoryId) {
        requireProjectRole(caller, projectId, ProjectRole.OWNER);
        LinkedRepository repository = repositories.findById(repositoryId)
                .filter(r -> r.projectId().equals(projectId))
                .filter(r -> r.status() != org.ngplatform.repo.domain.LinkStatus.UNLINKED)
                .orElseThrow(() -> Errors.notFound(RepoErrors.LINKED_REPOSITORY_NOT_FOUND,
                        "No linked repository %s in the project", repositoryId));
        repositories.findForUpdate(repository.installationId(), repository.externalRepoId())
                .ifPresent(r -> unlink(r, UnlinkReason.MANUAL));
    }

    /**
     * GitHub took access away: the installation's repositories (all of them when {@code externalRepoIds} is
     * null) become ACCESS_LOST. Called from webhooks, in their transaction.
     */
    @Transactional
    public void accessLost(long externalInstallationId, Collection<Long> externalRepoIds) {
        installations.findByExternalIdForUpdate(externalInstallationId).ifPresent(installation ->
                repositories.linkedForInstallationForUpdate(installation.id(), externalRepoIds).forEach(r -> {
                    if (r.accessLost()) {
                        repositories.update(r);
                        outbox.publish(RepoEvents.REPOSITORY_UNLINKED, r.id(),
                                RepoEvents.RepositoryUnlinked.of(r, UnlinkReason.ACCESS_LOST));
                    }
                }));
    }

    /** Unlinks the repositories of projects closed longer than the configured period; returns how many. */
    public int unlinkClosedProjects() {
        OffsetDateTime before = OffsetDateTime.now(clock).minus(config.linking().closedProjectUnlinkAfter());
        int total = 0;
        while (true) {
            int done = QuarkusTransaction.requiringNew().call(() -> {
                List<UUID> ids = repositories.linkedInProjectsClosedBefore(before, config.linking().batchSize());
                ids.forEach(id -> repositories.findById(id).flatMap(r ->
                                repositories.findForUpdate(r.installationId(), r.externalRepoId()))
                        .ifPresent(r -> unlink(r, UnlinkReason.PROJECT_CLOSED)));
                return ids.size();
            });
            total += done;
            if (done < config.linking().batchSize()) {
                return total;
            }
        }
    }

    private void unlink(LinkedRepository repository, UnlinkReason reason) {
        if (repository.status() == org.ngplatform.repo.domain.LinkStatus.UNLINKED) {
            return;
        }
        boolean announce = repository.unlink();
        repositories.update(repository);
        if (announce) {
            outbox.publish(RepoEvents.REPOSITORY_UNLINKED, repository.id(),
                    RepoEvents.RepositoryUnlinked.of(repository, reason));
        }
    }

    private void requireProjectRole(Caller caller, UUID projectId, ProjectRole... allowed) {
        UUID person = caller.personId();
        ProjectRole role = readModels.projectRole(projectId, person).orElse(null);
        if (role == null || !List.of(allowed).contains(role)) {
            throw Errors.forbidden(SharedErrorCodes.FORBIDDEN, "This needs a project role: %s",
                    String.join(" or ", List.of(allowed).stream().map(Enum::name).toList()));
        }
    }

    private static RuntimeException notFound(UUID installationId) {
        return Errors.notFound(RepoErrors.INSTALLATION_NOT_FOUND, "No installation %s", installationId);
    }

    private static RuntimeException notAccessible(long externalRepoId) {
        return Errors.conflict(RepoErrors.REPOSITORY_NOT_ACCESSIBLE,
                "The installation cannot access repository %d", externalRepoId);
    }

    private static String encodePage(int page) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString((PAGE_PREFIX + page).getBytes(StandardCharsets.UTF_8));
    }

    private static int decodePage(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return 1;
        }
        try {
            String value = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            if (value.startsWith(PAGE_PREFIX)) {
                int page = Integer.parseInt(value.substring(PAGE_PREFIX.length()));
                if (page >= 1) {
                    return page;
                }
            }
        } catch (IllegalArgumentException e) {
            // answered below
        }
        throw Errors.validation(List.of(new FieldError("cursor", "INVALID", "Unknown cursor")));
    }
}
