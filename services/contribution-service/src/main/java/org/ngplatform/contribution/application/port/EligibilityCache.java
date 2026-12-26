package org.ngplatform.contribution.application.port;

import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * contribution.verifier-eligibility (LLD 23.3: in process, 5 minutes): whether a verifier may decide on a version of
 * a contribution, for the attestation queue. Deciding itself always checks afresh.
 */
public interface EligibilityCache {

    boolean eligible(UUID verifierId, UUID contributionId, int versionNumber, BooleanSupplier check);
}
