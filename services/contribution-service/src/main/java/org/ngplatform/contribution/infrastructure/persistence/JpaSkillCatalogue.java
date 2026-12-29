package org.ngplatform.contribution.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.contribution.application.port.SkillCatalogue;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** contribution.skill_ref, in native SQL. */
@ApplicationScoped
public class JpaSkillCatalogue implements SkillCatalogue {

    private final EntityManager em;

    @Inject
    public JpaSkillCatalogue(@PersistenceUnit("contribution") EntityManager em) {
        this.em = em;
    }

    @Override
    public Set<UUID> unavailable(Collection<UUID> skillIds) {
        Set<UUID> missing = new HashSet<>(skillIds);
        if (missing.isEmpty()) {
            return missing;
        }
        List<?> active = em.createNativeQuery(
                        "select skill_id from contribution.skill_ref where skill_id in (:ids) and not retired")
                .setParameter("ids", skillIds).getResultList();
        active.forEach(id -> missing.remove(id instanceof UUID u ? u : UUID.fromString(id.toString())));
        return missing;
    }

    @Override
    public void published(UUID skillId, int taxonomyVersion) {
        save(skillId, false, taxonomyVersion);
    }

    @Override
    public void retired(UUID skillId, int taxonomyVersion) {
        save(skillId, true, taxonomyVersion);
    }

    private void save(UUID skillId, boolean retired, int version) {
        em.createNativeQuery("""
                insert into contribution.skill_ref (skill_id, retired, taxonomy_version) values (?1, ?2, ?3)
                on conflict (skill_id) do update set retired = excluded.retired,
                    taxonomy_version = excluded.taxonomy_version
                 where contribution.skill_ref.taxonomy_version <= excluded.taxonomy_version
                """).setParameter(1, skillId).setParameter(2, retired).setParameter(3, version).executeUpdate();
    }
}
