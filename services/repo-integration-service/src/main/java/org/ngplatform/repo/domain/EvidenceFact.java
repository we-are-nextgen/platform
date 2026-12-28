package org.ngplatform.repo.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * The answer to a fetch, as RepositoryEvidenceFetched carries it: either what GitHub reports about the item, or
 * UNAVAILABLE with the reason. Matching the author against the contributor's linked accounts is
 * contribution-service's work (LLD 23.5).
 */
public record EvidenceFact(EvidenceKind kind, String externalId, EvidenceState state, Long authorAccountId,
                           String authorLogin, UnavailableReason unavailableReason, String url, String revision) {

    public EvidenceFact {
        Objects.requireNonNull(kind);
        Objects.requireNonNull(externalId);
        Objects.requireNonNull(state);
        if ((state == EvidenceState.UNAVAILABLE) != (unavailableReason != null)) {
            throw new IllegalArgumentException("A reason goes with UNAVAILABLE, and only with it");
        }
        if (state != EvidenceState.UNAVAILABLE && url == null) {
            throw new IllegalArgumentException("An item that was read has a URL");
        }
    }

    public static EvidenceFact read(EvidenceKind kind, String externalId, RepositoryItem item) {
        return new EvidenceFact(kind, externalId, item.state(), item.authorAccountId(), item.authorLogin(), null,
                item.url(), item.revision());
    }

    /** No author, and a URL only when the repository is known. */
    public static EvidenceFact unavailable(EvidenceKind kind, String externalId, UnavailableReason reason,
                                           String url) {
        return new EvidenceFact(kind, externalId, EvidenceState.UNAVAILABLE, null, null, reason, url, null);
    }

    public boolean available() {
        return state != EvidenceState.UNAVAILABLE;
    }

    /** Changes when anything the fact says changes: webhook facts are published only then. */
    public String contentHash() {
        String canonical = String.join("\n", kind.name(), externalId, state.name(),
                String.valueOf(authorAccountId), String.valueOf(authorLogin), String.valueOf(url),
                String.valueOf(revision));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
