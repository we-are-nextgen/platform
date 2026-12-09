package org.ngplatform.profile.domain;

import org.junit.jupiter.api.Test;
import org.ngplatform.platform.errors.PlatformException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrganisationAndMembershipTest {

    private final OffsetDateTime now = OffsetDateTime.parse("2026-12-09T10:00:00Z");

    @Test
    void organisationNeedsVettingAndIgnoresRepeatedOutcomes() {
        Organisation o = Organisation.register(UUID.randomUUID(),
                new OrganisationDraft("Acme", OrganisationType.STARTUP, null, "NL", null, null), now);
        assertEquals(OrganisationStatus.PENDING_VETTING, o.status());
        PlatformException e = assertThrows(PlatformException.class, o::requireVetted);
        assertEquals(ProfileErrors.ORGANISATION_NOT_VETTED, e.code());
        assertTrue(o.applyVetting(true, now));
        assertFalse(o.applyVetting(true, now));
        o.requireVetted();
    }

    @Test
    void emailInvitationIsAddressedByEmailOnly() {
        UUID org = UUID.randomUUID();
        Membership m = Membership.invite(UUID.randomUUID(), org, null, " Sam@Example.org", MemberRole.MEMBER,
                UUID.randomUUID(), now);
        assertTrue(m.isAddressedTo(UUID.randomUUID(), "sam@example.org"));
        assertFalse(m.isAddressedTo(UUID.randomUUID(), "other@example.org"));
        UUID person = UUID.randomUUID();
        m.accept(person);
        assertEquals(MembershipStatus.ACTIVE, m.status());
        assertEquals(person, m.personId());
        assertFalse(m.isAddressedTo(person, "sam@example.org"), "no longer an open invitation");
    }

    @Test
    void accessLevelIsTheLatestValidGrant() {
        UUID org = UUID.randomUUID();
        var older = new AccessLevelGrant(UUID.randomUUID(), org, AccessLevel.FUNDED, "MANUAL", UUID.randomUUID(),
                "pilot", now.minusDays(10), now.minusDays(1));
        assertEquals(AccessLevel.BASE, AccessLevelGrant.current(List.of(older), now), "expired grant");
        var current = new AccessLevelGrant(UUID.randomUUID(), org, AccessLevel.FUNDED, "MANUAL", UUID.randomUUID(),
                "funded", now.minusDays(1), null);
        assertEquals(AccessLevel.FUNDED, AccessLevelGrant.current(List.of(older, current), now));
    }
}
