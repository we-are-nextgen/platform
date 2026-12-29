package org.ngplatform.repo.application.port;

import java.util.Collection;
import java.util.UUID;

/** Removes what this module holds about an erased person (PersonErased, LLD 23.5). */
public interface Erasure {

    /**
     * Deletes the person's project memberships and their accounts' signals, and removes their accounts from the
     * evidence authors and the installers of installations. Returns how many rows changed.
     */
    int erase(UUID personId, Collection<Long> externalAccountIds);
}
