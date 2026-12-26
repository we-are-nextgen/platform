package org.ngplatform.contribution.domain;

import java.time.OffsetDateTime;
import java.util.Set;

/**
 * What repo-integration-service read about a repository item (RepositoryEvidenceFetched), and the matching rule
 * of LLD 23.3: the item counts only when its author's numeric account ID is one of the contributor's linked
 * accounts. Logins can be renamed, so they are never compared.
 */
public record RepositoryFact(Long authorAccountId, String authorLogin, String state, String url,
                             OffsetDateTime fetchedAt) {

    public boolean matches(Set<Long> linkedAccountIds) {
        return authorAccountId != null && linkedAccountIds.contains(authorAccountId);
    }

    /** Whether the author is known at all; without it the item stays unverified and no flag is raised. */
    public boolean authorKnown() {
        return authorAccountId != null;
    }
}
