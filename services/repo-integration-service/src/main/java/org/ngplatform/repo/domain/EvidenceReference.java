package org.ngplatform.repo.domain;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A reference to an item in a repository, in the forms of the contracts: PULL_REQUEST and ISSUE a number (42),
 * REVIEW a pull request number and a review ID (42/1849302211), COMMIT a full SHA, COMMIT_RANGE two full SHAs in
 * compare notation (base...head).
 * <p>
 * Parsing is lenient (decided 2026-12-27 on PR #23): surrounding blanks, a leading {@code #} and upper-case SHAs are
 * accepted and {@link #externalId()} gives the exact contract form. Anything else is no reference: the fetch then
 * answers UNAVAILABLE with INVALID_REFERENCE instead of refusing the contribution.
 */
public record EvidenceReference(EvidenceKind kind, long number, long reviewId, String sha, String baseSha) {

    private static final Pattern NUMBER = Pattern.compile("#?([1-9][0-9]{0,9})");
    private static final Pattern REVIEW = Pattern.compile("#?([1-9][0-9]{0,9})/([1-9][0-9]{0,18})");
    private static final String SHA = "([0-9a-f]{40}|[0-9a-f]{64})";
    private static final Pattern COMMIT = Pattern.compile(SHA);
    private static final Pattern RANGE = Pattern.compile(SHA + "\\.\\.\\." + SHA);

    public static Optional<EvidenceReference> parse(EvidenceKind kind, String raw) {
        if (kind == null || raw == null) {
            return Optional.empty();
        }
        String s = raw.strip();
        return switch (kind) {
            case PULL_REQUEST, ISSUE -> match(NUMBER, s)
                    .map(m -> new EvidenceReference(kind, Long.parseLong(m.group(1)), 0, null, null));
            case REVIEW -> match(REVIEW, s).map(m -> new EvidenceReference(kind, Long.parseLong(m.group(1)),
                    Long.parseLong(m.group(2)), null, null));
            case COMMIT -> match(COMMIT, s.toLowerCase(Locale.ROOT))
                    .map(m -> new EvidenceReference(kind, 0, 0, m.group(1), null));
            case COMMIT_RANGE -> match(RANGE, s.toLowerCase(Locale.ROOT))
                    .filter(m -> !m.group(1).equals(m.group(2)))
                    .map(m -> new EvidenceReference(kind, 0, 0, m.group(2), m.group(1)));
        };
    }

    private static Optional<Matcher> match(Pattern pattern, String s) {
        Matcher m = pattern.matcher(s);
        return m.matches() ? Optional.of(m) : Optional.empty();
    }

    /** The reference in the exact form of the contracts. */
    public String externalId() {
        return switch (kind) {
            case PULL_REQUEST, ISSUE -> Long.toString(number);
            case REVIEW -> number + "/" + reviewId;
            case COMMIT -> sha;
            case COMMIT_RANGE -> baseSha + "..." + sha;
        };
    }
}
