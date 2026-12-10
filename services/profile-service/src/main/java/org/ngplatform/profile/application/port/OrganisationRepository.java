package org.ngplatform.profile.application.port;

import org.ngplatform.profile.domain.Organisation;

import java.util.Optional;
import java.util.UUID;

public interface OrganisationRepository {

    Optional<Organisation> findById(UUID id);

    /** Inserts or updates and sets the organisation's new version. */
    void save(Organisation organisation);
}
