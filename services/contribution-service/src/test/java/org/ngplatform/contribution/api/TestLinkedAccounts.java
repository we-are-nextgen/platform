package org.ngplatform.contribution.api;

import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import org.ngplatform.contribution.application.port.LinkedAccounts;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Linked accounts for @QuarkusTest, instead of calling profile-service. {@link #down} makes every call fail. */
@Alternative
@Priority(1)
@ApplicationScoped
public class TestLinkedAccounts implements LinkedAccounts {

    static final Map<UUID, Set<Long>> ACCOUNTS = new ConcurrentHashMap<>();
    static volatile boolean down;

    @Override
    public Set<Long> accountIds(UUID personId) {
        if (down) {
            throw new IllegalStateException("profile-service unavailable (test)");
        }
        return ACCOUNTS.getOrDefault(personId, Set.of());
    }
}
