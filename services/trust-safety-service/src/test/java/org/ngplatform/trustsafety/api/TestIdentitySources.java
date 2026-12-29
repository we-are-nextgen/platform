package org.ngplatform.trustsafety.api;

import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.SharedErrorCodes;
import org.ngplatform.trustsafety.application.port.IdentitySources;
import org.ngplatform.trustsafety.domain.IdentityInputs;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Stands in for profile-service and repo-integration-service in the tests. */
@Alternative
@Priority(1)
@ApplicationScoped
public class TestIdentitySources implements IdentitySources {

    static final Map<UUID, IdentityInputs> INPUTS = new ConcurrentHashMap<>();
    static final Set<UUID> DOWN = ConcurrentHashMap.newKeySet();

    @Override
    public IdentityInputs inputs(UUID personId) {
        if (DOWN.contains(personId)) {
            throw Errors.unavailable(SharedErrorCodes.DEPENDENCY_UNAVAILABLE, 30, "profile-service is unavailable");
        }
        return INPUTS.getOrDefault(personId, new IdentityInputs(null, null, null, null, false));
    }
}
