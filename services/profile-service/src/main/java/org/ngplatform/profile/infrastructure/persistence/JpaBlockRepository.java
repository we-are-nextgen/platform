package org.ngplatform.profile.infrastructure.persistence;

import io.quarkus.panache.common.Parameters;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.profile.application.port.BlockRepository;
import org.ngplatform.profile.domain.Block;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class JpaBlockRepository implements BlockRepository {

    private static final UUID MIN = new UUID(0, 0);

    private final BlockEntities store;

    @Inject
    public JpaBlockRepository(BlockEntities store) {
        this.store = store;
    }

    @Override
    public Optional<Block> findById(UUID id) {
        return store.findByIdOptional(id).map(JpaBlockRepository::toDomain);
    }

    @Override
    public Optional<Block> find(UUID blockerId, UUID blockedPersonId, UUID blockedOrganisationId) {
        return (blockedPersonId != null
                ? store.find("blockerId = ?1 and blockedPersonId = ?2", blockerId, blockedPersonId)
                : store.find("blockerId = ?1 and blockedOrganisationId = ?2", blockerId, blockedOrganisationId))
                .firstResultOptional().map(JpaBlockRepository::toDomain);
    }

    @Override
    public boolean blocks(UUID personId, UUID recruiterId, UUID organisationId) {
        return store.count("""
                        (blockerId = :person and (blockedPersonId = :recruiter or blockedOrganisationId = :org))
                        or (blockerId = :recruiter and blockedPersonId = :person)""",
                Parameters.with("person", personId).and("recruiter", recruiterId).and("org", organisationId)) > 0;
    }

    @Override
    public List<Block> listByBlocker(UUID blockerId, UUID after, int max) {
        return store.find("blockerId = ?1 and id > ?2 order by id", blockerId, after == null ? MIN : after)
                .page(0, max).list().stream().map(JpaBlockRepository::toDomain).toList();
    }

    @Override
    public void save(Block b) {
        BlockEntity e = new BlockEntity();
        e.id = b.id();
        e.blockerId = b.blockerId();
        e.blockedPersonId = b.blockedPersonId();
        e.blockedOrganisationId = b.blockedOrganisationId();
        e.createdAt = b.createdAt();
        store.persist(e);
    }

    @Override
    public void delete(UUID id) {
        store.deleteById(id);
    }

    private static Block toDomain(BlockEntity e) {
        return new Block(e.id, e.blockerId, e.blockedPersonId, e.blockedOrganisationId, e.createdAt);
    }
}
