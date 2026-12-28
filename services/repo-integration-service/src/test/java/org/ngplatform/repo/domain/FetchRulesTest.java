package org.ngplatform.repo.domain;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FetchRulesTest {

    static final UUID PROJECT = UUID.randomUUID();
    static final Optional<EvidenceReference> PR = EvidenceReference.parse(EvidenceKind.PULL_REQUEST, "1");

    static LinkedRepository repository(LinkStatus status) {
        return new LinkedRepository(UUID.randomUUID(), UUID.randomUUID(), PROJECT, 9, "acme/one", "main", false,
                false, status);
    }

    static Optional<UnavailableReason> blocked(LinkedRepository r, UUID project, InstallationStatus i,
                                               Optional<EvidenceReference> ref) {
        return FetchRules.blocked(r, project, i, ref);
    }

    @Test
    void aLinkedRepositoryOfTheProjectThroughAnActiveInstallationIsRead() {
        assertEquals(Optional.empty(), blocked(repository(LinkStatus.LINKED), PROJECT, InstallationStatus.ACTIVE, PR));
        assertEquals(Optional.empty(), blocked(repository(LinkStatus.LINKED), null, InstallationStatus.ACTIVE, PR));
    }

    @Test
    void evidenceCountsOnlyFromTheContributionsOwnProject() {
        assertEquals(Optional.of(UnavailableReason.NOT_LINKED), blocked(null, PROJECT, null, PR));
        assertEquals(Optional.of(UnavailableReason.NOT_LINKED),
                blocked(repository(LinkStatus.UNLINKED), PROJECT, InstallationStatus.ACTIVE, PR));
        assertEquals(Optional.of(UnavailableReason.NOT_LINKED),
                blocked(repository(LinkStatus.LINKED), UUID.randomUUID(), InstallationStatus.ACTIVE, PR));
    }

    @Test
    void aMalformedReferenceIsSaidSo() {
        assertEquals(Optional.of(UnavailableReason.INVALID_REFERENCE),
                blocked(repository(LinkStatus.LINKED), PROJECT, InstallationStatus.ACTIVE, Optional.empty()));
    }

    @Test
    void lostAccessAndInactiveInstallationsAreAccessLost() {
        assertEquals(Optional.of(UnavailableReason.ACCESS_LOST),
                blocked(repository(LinkStatus.ACCESS_LOST), PROJECT, InstallationStatus.ACTIVE, PR));
        assertEquals(Optional.of(UnavailableReason.ACCESS_LOST),
                blocked(repository(LinkStatus.LINKED), PROJECT, InstallationStatus.SUSPENDED, PR));
        assertEquals(Optional.of(UnavailableReason.ACCESS_LOST),
                blocked(repository(LinkStatus.LINKED), PROJECT, null, PR));
    }
}
