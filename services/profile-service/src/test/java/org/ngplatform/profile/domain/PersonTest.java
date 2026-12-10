package org.ngplatform.profile.domain;

import org.junit.jupiter.api.Test;
import org.ngplatform.platform.errors.PlatformException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PersonTest {

    private final OffsetDateTime now = OffsetDateTime.parse("2026-12-09T10:00:00Z");

    private Person person() {
        return Person.register(UUID.randomUUID(), "sub", "Amira", Persona.IT_PROFESSIONAL, "en", "Europe/Amsterdam", now);
    }

    @Test
    void registersWithPrivateDefaults() {
        Person p = person();
        assertEquals(PersonStatus.ACTIVE, p.status());
        for (ConsentType type : ConsentType.values()) {
            assertFalse(p.hasConsent(type));
        }
        assertFalse(p.isComplete());
    }

    @Test
    void completesOnceWhenRequiredFieldsAreSet() {
        Person p = person();
        ProfileUpdate partial = new ProfileUpdate(null, "Backend developer", null, null, null, null, null, null,
                null, UUID.randomUUID(), null, null, null);
        assertFalse(p.update(partial, now));
        ProfileUpdate rest = new ProfileUpdate(null, null, null, null, null, null, null, null, null, null,
                List.of(UUID.randomUUID()), null, null);
        assertTrue(p.update(rest, now));
        assertEquals(now, p.profileCompletedAt());
        assertFalse(p.update(rest, now.plusDays(1)), "completion is recorded once");
    }

    @Test
    void consentsRecordOnlyRealChanges() {
        Person p = person();
        var changed = p.changeConsents(Map.of(ConsentType.PUBLIC_PROFILE, true, ConsentType.PRODUCT_EMAIL, false), now);
        assertEquals(1, changed.size());
        assertTrue(p.hasConsent(ConsentType.PUBLIC_PROFILE));
        assertEquals(1, p.takeNewConsents().size());
        assertTrue(p.changeConsents(Map.of(ConsentType.PUBLIC_PROFILE, true), now).isEmpty());
    }

    @Test
    void erasureRemovesPersonalFieldsAndWithdrawsConsents() {
        Person p = person();
        p.update(new ProfileUpdate(null, "Headline", "Bio", "NL", "Almere", null, null, null, null, null, null,
                null, null), now);
        p.changeConsents(Map.of(ConsentType.RECRUITER_VISIBILITY, true), now);
        p.takeNewConsents();
        p.erase(now);
        assertEquals(PersonStatus.ERASED, p.status());
        assertEquals(Person.ERASED_NAME, p.displayName());
        assertNull(p.headline());
        assertNull(p.city());
        assertFalse(p.hasConsent(ConsentType.RECRUITER_VISIBILITY));
        assertEquals(1, p.takeNewConsents().size());
        assertThrows(PlatformException.class, () -> p.update(
                new ProfileUpdate("x", null, null, null, null, null, null, null, null, null, null, null, null), now));
    }
}
