package org.ngplatform.trustsafety.application.port;

import org.ngplatform.trustsafety.domain.IdentityInputs;

import java.util.UUID;

/**
 * Reads what the identity check needs from other services over their internal APIs: profile-service for the
 * declarations and the linked GitHub account, repo-integration-service for the account's public signals. Throws
 * DEPENDENCY_UNAVAILABLE when one of them cannot answer, so an outage never reads as a failed check.
 */
public interface IdentitySources {

    IdentityInputs inputs(UUID personId);
}
