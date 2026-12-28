package org.ngplatform.repo.domain;

import java.util.Objects;

/**
 * What GitHub reports about an item: its state, its author's numeric account ID and login (both absent when GitHub
 * knows no account, as for a commit whose e-mail is linked to none), its page and a revision that changes when the
 * item does. Never the title or the content: those stay on GitHub, so a private repository's items are safe to keep.
 */
public record RepositoryItem(EvidenceState state, Long authorAccountId, String authorLogin, String url,
                             String revision) {

    public RepositoryItem {
        Objects.requireNonNull(state);
        Objects.requireNonNull(url);
        if (state == EvidenceState.UNAVAILABLE) {
            throw new IllegalArgumentException("An item that was read is not UNAVAILABLE");
        }
        if (authorAccountId == null) {
            authorLogin = null;
        }
    }
}
