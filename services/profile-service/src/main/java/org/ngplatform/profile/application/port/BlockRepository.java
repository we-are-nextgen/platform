package org.ngplatform.profile.application.port;

import org.ngplatform.profile.domain.Block;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BlockRepository {

    Optional<Block> findById(UUID id);

    Optional<Block> find(UUID blockerId, UUID blockedPersonId, UUID blockedOrganisationId);

    /** True when the person blocked the recruiter or the organisation, or the recruiter blocked the person. */
    boolean blocks(UUID personId, UUID recruiterId, UUID organisationId);

    List<Block> listByBlocker(UUID blockerId, UUID after, int max);

    void save(Block block);

    void delete(UUID id);
}
