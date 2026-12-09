package org.ngplatform.profile.application.port;

import org.ngplatform.profile.domain.Membership;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MembershipRepository {

    Optional<Membership> findById(UUID id);

    /** The person's open (INVITED or ACTIVE) membership in the organisation. */
    Optional<Membership> findOpen(UUID organisationId, UUID personId);

    Optional<Membership> findOpenByEmail(UUID organisationId, String email);

    /** Open memberships of the organisation, ordered by ID, after the given ID. */
    List<Membership> listOpenByOrganisation(UUID organisationId, UUID after, int max);

    /** Open memberships of the person, ordered by ID, after the given ID. */
    List<Membership> listOpenByPerson(UUID personId, UUID after, int max);

    List<Membership> listActiveByPerson(UUID personId);

    long countActiveOwners(UUID organisationId);

    void save(Membership membership);
}
