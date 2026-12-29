package org.ngplatform.trustsafety.domain;

import java.time.OffsetDateTime;

/**
 * What the GitHub identity check looks at: the person's sign-up declarations from profile-service and, when a GitHub
 * account is linked, its public signals from repo-integration-service. Only public data; no documents.
 *
 * @param githubAccountId  the linked GitHub account's numeric ID, or null when none is linked
 * @param accountCreatedAt when GitHub says the account was created, or null when unknown
 * @param accountSuspended GitHub no longer shows the account
 */
public record IdentityInputs(OffsetDateTime adultDeclaredAt, OffsetDateTime termsAcceptedAt, Long githubAccountId,
                             OffsetDateTime accountCreatedAt, boolean accountSuspended) {
}
