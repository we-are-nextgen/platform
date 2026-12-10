package org.ngplatform.profile.domain;

import org.junit.jupiter.api.Test;
import org.ngplatform.platform.errors.PlatformException;

import java.time.Duration;
import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContactRulesTest {

    private final OffsetDateTime now = OffsetDateTime.parse("2026-12-09T10:00:00Z");
    private final ContactRules rules = new ContactRules(Duration.ofDays(90), 20, Duration.ofDays(30));

    private ContactRules.Facts ok() {
        return new ContactRules.Facts(true, true, true, false, false, null, 0, null);
    }

    private String code(ContactRules.Facts f) {
        return assertThrows(PlatformException.class, () -> rules.check(f, now)).code();
    }

    @Test
    void allChecksPass() {
        assertDoesNotThrow(() -> rules.check(ok(), now));
    }

    @Test
    void eachRuleHasItsCode() {
        assertEquals("ORGANISATION_NOT_VETTED", code(new ContactRules.Facts(false, true, true, false, false, null, 0, null)));
        assertEquals("FORBIDDEN", code(new ContactRules.Facts(true, false, true, false, false, null, 0, null)));
        assertEquals("CONTACT_NOT_ALLOWED", code(new ContactRules.Facts(true, true, false, false, false, null, 0, null)));
        assertEquals("BLOCKED", code(new ContactRules.Facts(true, true, true, true, false, null, 0, null)));
        assertEquals("CONTACT_ALREADY_PENDING", code(new ContactRules.Facts(true, true, true, false, true, null, 0, null)));
    }

    @Test
    void cooldownAndWeeklyLimitGiveRetryAfter() {
        PlatformException cooldown = assertThrows(PlatformException.class, () -> rules.check(
                new ContactRules.Facts(true, true, true, false, false, now.minusDays(10), 0, null), now));
        assertEquals("CONTACT_COOLDOWN", cooldown.code());
        assertEquals(Duration.ofDays(80).toSeconds(), cooldown.retryAfterSeconds().longValue());
        assertDoesNotThrow(() -> rules.check(
                new ContactRules.Facts(true, true, true, false, false, now.minusDays(91), 0, null), now));

        PlatformException weekly = assertThrows(PlatformException.class, () -> rules.check(
                new ContactRules.Facts(true, true, true, false, false, null, 20, now.minusDays(6)), now));
        assertEquals("CONTACT_WEEKLY_LIMIT", weekly.code());
        assertTrue(weekly.retryAfterSeconds() <= Duration.ofDays(1).toSeconds());
    }

    @Test
    void pendingRequestExpires() {
        ContactRequest r = ContactRequest.send(java.util.UUID.randomUUID(), java.util.UUID.randomUUID(),
                java.util.UUID.randomUUID(), java.util.UUID.randomUUID(), "Hello", now, Duration.ofDays(30));
        assertTrue(r.expireIfDue(now.plusDays(31)));
        assertEquals(ContactStatus.EXPIRED, r.status());
    }
}
