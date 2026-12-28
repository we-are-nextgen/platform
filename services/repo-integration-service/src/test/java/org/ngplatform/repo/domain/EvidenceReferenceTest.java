package org.ngplatform.repo.domain;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EvidenceReferenceTest {

    static final String A = "0123456789abcdef0123456789abcdef01234567";
    static final String B = "fedcba9876543210fedcba9876543210fedcba98";

    static String id(EvidenceKind kind, String raw) {
        return EvidenceReference.parse(kind, raw).orElseThrow().externalId();
    }

    @Test
    void numbersAreReadLeniently() {
        assertEquals("42", id(EvidenceKind.PULL_REQUEST, "42"));
        assertEquals("42", id(EvidenceKind.PULL_REQUEST, " #42 "));
        assertEquals("7", id(EvidenceKind.ISSUE, "#7"));
        assertEquals(42, EvidenceReference.parse(EvidenceKind.PULL_REQUEST, "42").orElseThrow().number());
    }

    @Test
    void reviewsNameThePullRequestAndTheReview() {
        EvidenceReference r = EvidenceReference.parse(EvidenceKind.REVIEW, "#42/1849302211").orElseThrow();
        assertEquals(42, r.number());
        assertEquals(1849302211L, r.reviewId());
        assertEquals("42/1849302211", r.externalId());
    }

    @Test
    void shasAreFullAndLowerCase() {
        assertEquals(A, id(EvidenceKind.COMMIT, A.toUpperCase()));
        assertEquals(A + "..." + B, id(EvidenceKind.COMMIT_RANGE, " " + A + "..." + B.toUpperCase()));
        EvidenceReference range = EvidenceReference.parse(EvidenceKind.COMMIT_RANGE, A + "..." + B).orElseThrow();
        assertEquals(A, range.baseSha());
        assertEquals(B, range.sha());
        assertEquals(64, id(EvidenceKind.COMMIT, "a".repeat(64)).length());
    }

    @Test
    void anythingElseIsNoReference() {
        for (String bad : new String[]{"", "0", "-1", "42a", "pull/42", "https://github.com/a/b/pull/42",
                "12345678901"}) {
            assertTrue(EvidenceReference.parse(EvidenceKind.PULL_REQUEST, bad).isEmpty(), bad);
        }
        assertTrue(EvidenceReference.parse(EvidenceKind.REVIEW, "42").isEmpty());
        assertTrue(EvidenceReference.parse(EvidenceKind.COMMIT, A.substring(0, 7)).isEmpty());
        assertTrue(EvidenceReference.parse(EvidenceKind.COMMIT_RANGE, A + ".." + B).isEmpty());
        assertTrue(EvidenceReference.parse(EvidenceKind.COMMIT_RANGE, A + "..." + A).isEmpty());
        assertTrue(EvidenceReference.parse(EvidenceKind.ISSUE, null).isEmpty());
        assertEquals(Optional.empty(), EvidenceReference.parse(null, "42"));
    }
}
