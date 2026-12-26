package org.ngplatform.repo.domain;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * A GitHub App installation (LLD 23.5). It is created from the installation webhook and claimed by an owner of
 * the organisation the GitHub account belongs to. Only the person who installed the App on GitHub, through one of
 * their linked accounts, can see an unclaimed installation and claim it: otherwise any organisation owner who
 * learnt its ID could take over someone else's repositories.
 */
public final class Installation {

    public static final String PROVIDER = "GITHUB";

    private final UUID id;
    private final long externalInstallationId;
    private String accountLogin;
    private String accountType;
    private final Long installedByAccountId;
    private UUID organisationId;
    private InstallationStatus status;

    public Installation(UUID id, long externalInstallationId, String accountLogin, String accountType,
                        Long installedByAccountId, UUID organisationId, InstallationStatus status) {
        this.id = Objects.requireNonNull(id);
        this.externalInstallationId = externalInstallationId;
        this.accountLogin = Objects.requireNonNull(accountLogin);
        this.accountType = Objects.requireNonNull(accountType);
        this.installedByAccountId = installedByAccountId;
        this.organisationId = organisationId;
        this.status = Objects.requireNonNull(status);
    }

    /** What a claim attempt means for this caller. */
    public enum Claim {
        /** Claimed now: publish InstallationChanged. */
        CLAIMED,
        /** Already claimed by the same organisation: nothing changes. */
        ALREADY_CLAIMED,
        /** Not visible to this caller: answered as not found, so it reveals nothing. */
        NOT_VISIBLE
    }

    /**
     * Claims the installation for the organisation. The caller's organisation role is checked by the use case;
     * this rule decides whether the installation is theirs to claim.
     */
    public Claim claim(UUID organisation, Set<Long> callerAccountIds) {
        Objects.requireNonNull(organisation);
        if (organisation.equals(organisationId)) {
            return Claim.ALREADY_CLAIMED;
        }
        if (!visibleUnclaimed(callerAccountIds)) {
            return Claim.NOT_VISIBLE;
        }
        organisationId = organisation;
        return Claim.CLAIMED;
    }

    /** An active, unclaimed installation the caller made on GitHub with one of their linked accounts. */
    public boolean visibleUnclaimed(Set<Long> callerAccountIds) {
        return organisationId == null && status == InstallationStatus.ACTIVE && installedByAccountId != null
                && callerAccountIds.contains(installedByAccountId);
    }

    /** Applies a status from GitHub. True when it changed. */
    public boolean changeStatus(InstallationStatus next) {
        if (status == next) {
            return false;
        }
        status = Objects.requireNonNull(next);
        return true;
    }

    /** GitHub accounts can be renamed; the latest webhook wins. True when anything changed. */
    public boolean refreshAccount(String login, String type) {
        boolean changed = !accountLogin.equals(login) || !accountType.equals(type);
        accountLogin = Objects.requireNonNull(login);
        accountType = Objects.requireNonNull(type);
        return changed;
    }

    public UUID id() {
        return id;
    }

    public long externalInstallationId() {
        return externalInstallationId;
    }

    public String accountLogin() {
        return accountLogin;
    }

    public String accountType() {
        return accountType;
    }

    public Long installedByAccountId() {
        return installedByAccountId;
    }

    public UUID organisationId() {
        return organisationId;
    }

    public InstallationStatus status() {
        return status;
    }
}
