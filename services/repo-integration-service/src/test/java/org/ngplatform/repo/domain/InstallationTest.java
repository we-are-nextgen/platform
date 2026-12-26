package org.ngplatform.repo.domain;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstallationTest {

    static final long INSTALLER = 501L;
    static final UUID ORG = UUID.randomUUID();
    static final UUID OTHER_ORG = UUID.randomUUID();

    static Installation unclaimed(Long installedBy, InstallationStatus status) {
        return new Installation(UUID.randomUUID(), 42L, "acme", "Organization", installedBy, null, status);
    }

    @Test
    void theInstallerClaimsForTheirOrganisation() {
        Installation i = unclaimed(INSTALLER, InstallationStatus.ACTIVE);
        assertEquals(Installation.Claim.CLAIMED, i.claim(ORG, Set.of(7L, INSTALLER)));
        assertEquals(ORG, i.organisationId());
    }

    @Test
    void claimingAgainChangesNothing() {
        Installation i = unclaimed(INSTALLER, InstallationStatus.ACTIVE);
        i.claim(ORG, Set.of(INSTALLER));
        assertEquals(Installation.Claim.ALREADY_CLAIMED, i.claim(ORG, Set.of()));
        assertEquals(ORG, i.organisationId());
    }

    @Test
    void anotherOrganisationCannotTakeIt() {
        Installation i = unclaimed(INSTALLER, InstallationStatus.ACTIVE);
        i.claim(ORG, Set.of(INSTALLER));
        assertEquals(Installation.Claim.NOT_VISIBLE, i.claim(OTHER_ORG, Set.of(INSTALLER)));
        assertEquals(ORG, i.organisationId());
    }

    @Test
    void onlyTheInstallerSeesAnUnclaimedInstallation() {
        Installation i = unclaimed(INSTALLER, InstallationStatus.ACTIVE);
        assertEquals(Installation.Claim.NOT_VISIBLE, i.claim(ORG, Set.of(7L)));
        assertEquals(Installation.Claim.NOT_VISIBLE, i.claim(ORG, Set.of()));
        assertNull(i.organisationId());
    }

    @Test
    void anUnknownInstallerMeansNobodyCanClaim() {
        Installation i = unclaimed(null, InstallationStatus.ACTIVE);
        assertEquals(Installation.Claim.NOT_VISIBLE, i.claim(ORG, Set.of(INSTALLER)));
    }

    @Test
    void suspendedOrRemovedInstallationsCannotBeClaimed() {
        assertEquals(Installation.Claim.NOT_VISIBLE,
                unclaimed(INSTALLER, InstallationStatus.SUSPENDED).claim(ORG, Set.of(INSTALLER)));
        assertEquals(Installation.Claim.NOT_VISIBLE,
                unclaimed(INSTALLER, InstallationStatus.REMOVED).claim(ORG, Set.of(INSTALLER)));
    }

    @Test
    void statusAndAccountChangesAreReported() {
        Installation i = unclaimed(INSTALLER, InstallationStatus.ACTIVE);
        assertFalse(i.changeStatus(InstallationStatus.ACTIVE));
        assertTrue(i.changeStatus(InstallationStatus.SUSPENDED));
        assertFalse(i.refreshAccount("acme", "Organization"));
        assertTrue(i.refreshAccount("acme-renamed", "Organization"));
        assertEquals("acme-renamed", i.accountLogin());
    }
}
