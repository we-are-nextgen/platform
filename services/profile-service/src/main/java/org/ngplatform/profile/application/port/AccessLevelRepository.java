package org.ngplatform.profile.application.port;

import org.ngplatform.profile.domain.AccessLevelGrant;

import java.util.List;
import java.util.UUID;

public interface AccessLevelRepository {

    void append(AccessLevelGrant grant);

    List<AccessLevelGrant> all(UUID organisationId);

    List<AccessLevelGrant> list(UUID organisationId, UUID after, int max);
}
