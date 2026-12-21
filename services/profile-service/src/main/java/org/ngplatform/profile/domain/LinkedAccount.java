package org.ngplatform.profile.domain;

import java.util.Objects;

/**
 * A repository account linked to a person in Keycloak. The external ID is the provider's numeric account ID,
 * which stays the same when the login is renamed, so matching always uses it.
 */
public record LinkedAccount(Provider provider, long externalAccountId, String login) {

    /** Providers that host repositories. Other sign-in providers, such as Google, are not repository accounts. */
    public enum Provider { GITHUB, GITLAB }

    public LinkedAccount {
        Objects.requireNonNull(provider);
    }
}
