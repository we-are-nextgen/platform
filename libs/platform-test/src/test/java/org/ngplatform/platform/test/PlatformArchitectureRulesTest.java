package org.ngplatform.platform.test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;
import org.ngplatform.platform.security.PersonContext;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlatformArchitectureRulesTest {

    private final JavaClasses sample = new ClassFileImporter().importPackages("org.ngplatform.sample");

    @Test
    void sampleServiceFollowsTheRules() {
        PlatformArchitectureRules.layers("org.ngplatform.sample").check(sample);
        PlatformArchitectureRules.domainIsPlain("org.ngplatform.sample").check(sample);
        PlatformArchitectureRules.noOtherServices("org.ngplatform.sample").check(sample);
    }

    @Test
    void testPeopleBuildsContexts() {
        UUID org = UUID.randomUUID();
        PersonContext owner = TestPeople.person().inOrganisation(org, "OWNER").withConsent("PUBLIC_PROFILE").build();
        assertTrue(owner.hasOrgRole(org, "OWNER"));
        assertTrue(owner.hasConsent("PUBLIC_PROFILE"));
        assertFalse(TestPeople.person().suspended().build().active());
    }
}
