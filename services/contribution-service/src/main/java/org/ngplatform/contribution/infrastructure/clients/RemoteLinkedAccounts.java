package org.ngplatform.contribution.infrastructure.clients;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.eclipse.microprofile.faulttolerance.Timeout;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.ngplatform.contribution.application.port.LinkedAccounts;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Linked accounts from profile-service. No fallback: when profile-service or Keycloak cannot answer (503), the
 * exception reaches the consumer and the event is retried, so an outage is never read as "nothing linked".
 */
@ApplicationScoped
public class RemoteLinkedAccounts implements LinkedAccounts {

    private final ProfileLinkedAccountsClient client;

    @Inject
    public RemoteLinkedAccounts(@RestClient ProfileLinkedAccountsClient client) {
        this.client = client;
    }

    @Override
    @Timeout(2000)
    @Retry(maxRetries = 1)
    public Set<Long> accountIds(UUID personId) {
        var answer = client.linkedAccounts(personId);
        if (answer == null || answer.accounts() == null) {
            return Set.of();
        }
        return answer.accounts().stream().map(ProfileLinkedAccountsClient.LinkedAccountDto::externalAccountId)
                .filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
    }
}
