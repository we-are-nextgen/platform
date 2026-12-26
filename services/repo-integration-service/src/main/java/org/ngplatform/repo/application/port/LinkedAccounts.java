package org.ngplatform.repo.application.port;

import java.util.Set;
import java.util.UUID;

/** The GitHub account IDs a person has linked, from profile-service (LLD 9). */
public interface LinkedAccounts {

    /** Fails when profile-service cannot answer: an empty set would wrongly mean "nothing linked". */
    Set<Long> accountIds(UUID personId);
}
