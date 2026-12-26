package org.ngplatform.repo.api;

import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import org.ngplatform.repo.application.port.LinkedAccounts;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Linked accounts without profile-service. */
@Alternative
@Priority(1)
@ApplicationScoped
public class TestLinkedAccounts implements LinkedAccounts {

    static final Map<UUID, Set<Long>> ACCOUNTS = new ConcurrentHashMap<>();

    @Override
    public Set<Long> accountIds(UUID personId) {
        return ACCOUNTS.getOrDefault(personId, Set.of());
    }
}
