package org.ngplatform.repo.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.SharedErrorCodes;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.repo.application.events.RepoEvents;
import org.ngplatform.repo.application.port.Caller;
import org.ngplatform.repo.application.port.Cursors;
import org.ngplatform.repo.application.port.InstallationRepository;
import org.ngplatform.repo.application.port.LinkedAccounts;
import org.ngplatform.repo.application.port.Page;
import org.ngplatform.repo.application.port.ReadModels;
import org.ngplatform.repo.domain.Installation;
import org.ngplatform.repo.domain.InstallationStatus;
import org.ngplatform.repo.domain.RepoErrors;
import org.ngplatform.repo.domain.WebhookOutcome;

import java.util.Set;
import java.util.UUID;

/** GitHub App installations: kept from webhooks, listed and claimed by organisation owners (LLD 23.5). */
@ApplicationScoped
public class InstallationService {

    static final String OWNER = "OWNER";
    /** Organisations in these states cannot take on new installations. */
    private static final Set<String> BLOCKED_ORGANISATIONS = Set.of("SUSPENDED", "REJECTED");
    /** The GitHub account types the contract knows; installations on other kinds (enterprises) are not used. */
    private static final Set<String> ACCOUNT_TYPES = Set.of("User", "Organization");

    private final InstallationRepository installations;
    private final LinkedAccounts linkedAccounts;
    private final ReadModels readModels;
    private final Outbox outbox;

    @Inject
    public InstallationService(InstallationRepository installations, LinkedAccounts linkedAccounts,
                               ReadModels readModels, @PlatformModule("repo") Outbox outbox) {
        this.installations = installations;
        this.linkedAccounts = linkedAccounts;
        this.readModels = readModels;
        this.outbox = outbox;
    }

    /**
     * Applies an {@code installation} webhook. Only the person who created the installation may later claim it,
     * so the installer is recorded from {@code created} only; any other action may have been sent by someone else.
     */
    @Transactional
    public WebhookOutcome fromWebhook(String action, long externalInstallationId, String login, String accountType,
                                      Long senderAccountId) {
        InstallationStatus status = switch (action == null ? "" : action) {
            case "created", "unsuspend" -> InstallationStatus.ACTIVE;
            case "suspend" -> InstallationStatus.SUSPENDED;
            case "deleted" -> InstallationStatus.REMOVED;
            default -> null;
        };
        if (status == null || !ACCOUNT_TYPES.contains(accountType)) {
            return WebhookOutcome.IGNORED;
        }
        var existing = installations.findByExternalIdForUpdate(externalInstallationId);
        if (existing.isEmpty()) {
            Installation created = new Installation(Ids.newId(), externalInstallationId, login, accountType,
                    "created".equals(action) ? senderAccountId : null, null, status);
            installations.insert(created);
            publish(created);
            return WebhookOutcome.PROCESSED;
        }
        Installation installation = existing.get();
        boolean changed = installation.refreshAccount(login, accountType) | installation.changeStatus(status);
        if (changed) {
            installations.update(installation);
            publish(installation);
        }
        return WebhookOutcome.PROCESSED;
    }

    /**
     * {@code GET /organisations/{orgId}/installations}: the organisation's installations, or with
     * {@code unclaimed} the unclaimed ones the caller made on GitHub.
     */
    @Transactional
    public Page<Installation> list(Caller caller, UUID organisationId, boolean unclaimed, String cursor,
                                   Integer limit) {
        caller.requireOrgRole(organisationId, OWNER);
        UUID after = Cursors.decode(cursor);
        int size = Cursors.limit(limit);
        if (!unclaimed) {
            return Cursors.page(installations.claimedBy(organisationId, after, size + 1), size, Installation::id);
        }
        Set<Long> accounts = linkedAccounts.accountIds(caller.personId());
        if (accounts.isEmpty()) {
            return new Page<>(java.util.List.of(), null);
        }
        return Cursors.page(installations.unclaimedInstalledBy(accounts, after, size + 1), size, Installation::id);
    }

    /**
     * {@code POST /organisations/{orgId}/installations/{installationId}/claim}. Repeating a claim answers the
     * same; an installation the caller may not claim is answered as not found, so its existence stays hidden.
     */
    @Transactional
    public Installation claim(Caller caller, UUID organisationId, UUID installationId) {
        caller.requireOrgRole(organisationId, OWNER);
        String organisationStatus = readModels.organisationStatus(organisationId).orElse(null);
        if (organisationStatus != null && BLOCKED_ORGANISATIONS.contains(organisationStatus)) {
            throw Errors.forbidden(SharedErrorCodes.FORBIDDEN, "The organisation is %s",
                    organisationStatus.toLowerCase(java.util.Locale.ROOT));
        }
        Installation installation = installations.findById(installationId).orElseThrow(() -> notFound(installationId));
        Set<Long> accounts = installation.organisationId() == null
                ? linkedAccounts.accountIds(caller.personId()) : Set.of();
        installation = installations.findByExternalIdForUpdate(installation.externalInstallationId())
                .orElseThrow(() -> notFound(installationId));
        switch (installation.claim(organisationId, accounts)) {
            case CLAIMED -> {
                installations.update(installation);
                publish(installation);
            }
            case ALREADY_CLAIMED -> {
            }
            case NOT_VISIBLE -> throw notFound(installationId);
        }
        return installation;
    }

    private void publish(Installation installation) {
        outbox.publish(RepoEvents.INSTALLATION_CHANGED, installation.id(),
                RepoEvents.InstallationChanged.of(installation));
    }

    private static RuntimeException notFound(UUID installationId) {
        return Errors.notFound(RepoErrors.INSTALLATION_NOT_FOUND, "No installation %s", installationId);
    }
}
