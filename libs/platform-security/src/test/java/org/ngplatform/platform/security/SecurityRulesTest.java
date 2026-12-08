package org.ngplatform.platform.security;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityRulesTest {

    @Test
    void authLevelsAreOrdered() {
        assertTrue(AuthLevels.satisfies("step-up", "step-up"));
        assertTrue(AuthLevels.satisfies("step-up", "aal2"));
        assertFalse(AuthLevels.satisfies("aal1", "step-up"));
        assertFalse(AuthLevels.satisfies(null, "step-up"));
        assertTrue(AuthLevels.satisfies(null, null));
        assertTrue(AuthLevels.satisfies("custom", "custom"));
        assertFalse(AuthLevels.satisfies("aal2", "custom"));
    }

    @Test
    void organisationRoles() {
        UUID org = UUID.randomUUID();
        PersonContext person = new PersonContext(UUID.randomUUID(), "sub", "ACTIVE", "en",
                Set.of("RECRUITER_VISIBILITY"),
                List.of(new PersonContext.OrganisationAccess(org, "OWNER", "BASE", true)));

        assertTrue(person.hasOrgRole(org, "OWNER", "MEMBER"));
        assertFalse(person.hasOrgRole(org, "RECRUITER"));
        assertFalse(person.hasOrgRole(UUID.randomUUID(), "OWNER"));
        assertTrue(person.hasConsent("RECRUITER_VISIBILITY"));
        assertTrue(person.active());
    }
}
