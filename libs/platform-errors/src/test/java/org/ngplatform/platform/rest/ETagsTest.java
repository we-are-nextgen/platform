package org.ngplatform.platform.rest;

import org.junit.jupiter.api.Test;
import org.ngplatform.platform.errors.PlatformException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ETagsTest {

    @Test
    void matchesQuotedWeakAndWildcard() {
        assertEquals("\"3\"", ETags.of(3));
        assertDoesNotThrow(() -> ETags.requireMatch("\"3\"", 3));
        assertDoesNotThrow(() -> ETags.requireMatch("W/\"3\"", 3));
        assertDoesNotThrow(() -> ETags.requireMatch("\"1\", \"3\"", 3));
        assertDoesNotThrow(() -> ETags.requireMatch("*", 3));
    }

    @Test
    void missingIs428AndStaleIs412() {
        assertEquals(428, assertThrows(PlatformException.class, () -> ETags.requireMatch(null, 3)).status());
        assertEquals(412, assertThrows(PlatformException.class, () -> ETags.requireMatch("\"2\"", 3)).status());
    }
}
