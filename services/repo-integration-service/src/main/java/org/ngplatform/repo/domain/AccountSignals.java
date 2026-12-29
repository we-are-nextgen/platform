package org.ngplatform.repo.domain;

import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * Public signals about a GitHub account, for the identity check (LLD 23.5, Solution Design "Identity checks"):
 * public data only. GitHub does not report suspension publicly; a suspended or deleted account disappears, so an
 * account seen before that GitHub no longer shows is {@code suspended}.
 */
public record AccountSignals(long externalAccountId, String login, OffsetDateTime accountCreatedAt, boolean suspended,
                             int publicRepos, OffsetDateTime fetchedAt) {

    public AccountSignals {
        Objects.requireNonNull(login);
        Objects.requireNonNull(fetchedAt);
    }

    /** GitHub no longer shows the account: the last known data, marked suspended. */
    public AccountSignals gone(OffsetDateTime now) {
        return new AccountSignals(externalAccountId, login, accountCreatedAt, true, publicRepos, now);
    }
}
