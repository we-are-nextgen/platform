package org.ngplatform.project.application.port;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Local copy of organisation names and statuses, kept from profile-service's OrganisationChanged. */
public interface OrganisationDirectory {

    record OrganisationInfo(UUID id, String name, String status) {

        public boolean vetted() {
            return "VETTED".equals(status);
        }
    }

    Optional<OrganisationInfo> find(UUID organisationId);

    Map<UUID, String> names(Collection<UUID> organisationIds);

    void save(OrganisationInfo organisation);
}
