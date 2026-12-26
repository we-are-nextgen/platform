package org.ngplatform.contribution.application.port;

import java.util.Set;
import java.util.UUID;

/**
 * The repository accounts linked to a person in Keycloak, read from profile-service
 * ({@code GET /internal/v1/people/{personId}/linked-accounts}, LLD 23.3). Answers the providers' numeric account
 * IDs. Throws when profile-service cannot answer, so the event is retried instead of read as "nothing linked".
 */
public interface LinkedAccounts {

    Set<Long> accountIds(UUID personId);
}
