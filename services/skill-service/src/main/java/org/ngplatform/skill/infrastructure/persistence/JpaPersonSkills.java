package org.ngplatform.skill.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.skill.application.Views;
import org.ngplatform.skill.application.port.PersonSkillRepository;
import org.ngplatform.skill.domain.LevelEvidence;
import org.ngplatform.skill.domain.PersonSkill;
import org.ngplatform.skill.domain.SkillLevel;

import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** person_skill and person_skill_evidence in plain SQL. */
@ApplicationScoped
public class JpaPersonSkills implements PersonSkillRepository {

    private final EntityManager em;

    @Inject
    public JpaPersonSkills(@PersistenceUnit("skill") EntityManager em) {
        this.em = em;
    }

    @Override
    public Optional<PersonSkill> findForUpdate(UUID personId, UUID skillId) {
        List<?> rows = em.createNativeQuery("""
                        select level, declared, verified_count, distinct_verifiers, level3_count, mentoring_count,
                          first_evidence_at, last_evidence_at, dated
                        from skill.person_skill where person_id = ?1 and skill_id = ?2 for update""")
                .setParameter(1, personId).setParameter(2, skillId).getResultList();
        return rows.stream().findFirst().map(row -> {
            Object[] r = (Object[]) row;
            return new PersonSkill(personId, skillId, SkillLevel.valueOf((String) r[0]), (Boolean) r[1],
                    ((Number) r[2]).intValue(), ((Number) r[3]).intValue(), ((Number) r[4]).intValue(),
                    ((Number) r[5]).intValue(), Sql.time(r[6]), Sql.time(r[7]), (Boolean) r[8]);
        });
    }

    @Override
    public void save(PersonSkill s, OffsetDateTime now) {
        Sql.query(em, """
                        insert into skill.person_skill (person_id, skill_id, level, declared, verified_count,
                          distinct_verifiers, level3_count, mentoring_count, first_evidence_at, last_evidence_at, dated,
                          updated_at) values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12)
                        on conflict (person_id, skill_id) do update set level = excluded.level,
                          declared = excluded.declared, verified_count = excluded.verified_count,
                          distinct_verifiers = excluded.distinct_verifiers, level3_count = excluded.level3_count,
                          mentoring_count = excluded.mentoring_count, first_evidence_at = excluded.first_evidence_at,
                          last_evidence_at = excluded.last_evidence_at, dated = excluded.dated,
                          updated_at = excluded.updated_at""")
                .setParameter(1, s.personId()).setParameter(2, s.skillId()).setParameter(3, s.level().name())
                .setParameter(4, s.declared()).setParameter(5, s.verifiedCount())
                .setParameter(6, s.distinctVerifiers()).setParameter(7, s.level3Count())
                .setParameter(8, s.mentoringCount()).setParameter(9, s.firstEvidenceAt(), OffsetDateTime.class)
                .setParameter(10, s.lastEvidenceAt(), OffsetDateTime.class).setParameter(11, s.dated())
                .setParameter(12, now).executeUpdate();
    }

    @Override
    public void delete(UUID personId, UUID skillId) {
        em.createNativeQuery("delete from skill.person_skill where person_id = ?1 and skill_id = ?2")
                .setParameter(1, personId).setParameter(2, skillId).executeUpdate();
    }

    @Override
    public Set<UUID> declared(UUID personId) {
        List<?> rows = em.createNativeQuery("select skill_id from skill.person_skill where person_id = ?1 and declared")
                .setParameter(1, personId).getResultList();
        return rows.stream().map(Sql::uuid).collect(Collectors.toSet());
    }

    @Override
    public Views.PersonSkills list(UUID personId) {
        List<?> rows = em.createNativeQuery("""
                        select ps.skill_id, s.code, cast(s.names as text), ps.level, ps.declared, ps.verified_count,
                          ps.distinct_verifiers, ps.dated, ps.last_evidence_at
                        from skill.person_skill ps join skill.skill s on s.id = ps.skill_id
                        where ps.person_id = ?1 order by s.code""")
                .setParameter(1, personId).getResultList();
        return new Views.PersonSkills(personId, rows.stream().map(row -> {
            Object[] r = (Object[]) row;
            return new Views.PersonSkillView(Sql.uuid(r[0]), (String) r[1], Json.names(r[2]),
                    SkillLevel.valueOf((String) r[3]), (Boolean) r[4], ((Number) r[5]).intValue(),
                    ((Number) r[6]).intValue(), (Boolean) r[7], Sql.time(r[8]));
        }).toList());
    }

    @Override
    public List<LevelEvidence> evidence(UUID personId, UUID skillId) {
        List<?> rows = em.createNativeQuery("""
                        select contribution_id, verifier_id, level, type, counts, attested_at
                        from skill.person_skill_evidence where person_id = ?1 and skill_id = ?2""")
                .setParameter(1, personId).setParameter(2, skillId).getResultList();
        return rows.stream().map(row -> {
            Object[] r = (Object[]) row;
            return new LevelEvidence(Sql.uuid(r[0]), Sql.uuid(r[1]), ((Number) r[2]).intValue(), (String) r[3],
                    (Boolean) r[4], Sql.time(r[5]));
        }).toList();
    }

    @Override
    public Set<Key> replaceEvidence(UUID contributionId, UUID personId, Set<UUID> skillIds, UUID verifierId, int level,
                                    String contributionType, boolean counts, OffsetDateTime attestedAt) {
        Set<Key> keys = removeEvidence(contributionId);
        for (UUID skillId : skillIds) {
            em.createNativeQuery("""
                            insert into skill.person_skill_evidence (person_id, skill_id, contribution_id, verifier_id,
                              level, type, counts, attested_at) values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8)""")
                    .setParameter(1, personId).setParameter(2, skillId).setParameter(3, contributionId)
                    .setParameter(4, verifierId).setParameter(5, (short) level).setParameter(6, contributionType)
                    .setParameter(7, counts).setParameter(8, attestedAt).executeUpdate();
            keys.add(new Key(personId, skillId));
        }
        return keys;
    }

    @Override
    public Set<Key> removeEvidence(UUID contributionId) {
        Set<Key> keys = keysOf(contributionId);
        em.createNativeQuery("delete from skill.person_skill_evidence where contribution_id = ?1")
                .setParameter(1, contributionId).executeUpdate();
        return keys;
    }

    @Override
    public Set<Key> countEvidence(UUID contributionId) {
        Set<Key> keys = keysOf(contributionId);
        em.createNativeQuery("update skill.person_skill_evidence set counts = true where contribution_id = ?1")
                .setParameter(1, contributionId).executeUpdate();
        return keys;
    }

    @Override
    public List<Key> becomingDated(OffsetDateTime cutoff, int limit) {
        List<?> rows = em.createNativeQuery("""
                        select person_id, skill_id from skill.person_skill
                        where not dated and last_evidence_at < ?1 order by last_evidence_at limit ?2""")
                .setParameter(1, cutoff).setParameter(2, limit).getResultList();
        return rows.stream().map(row -> {
            Object[] r = (Object[]) row;
            return new Key(Sql.uuid(r[0]), Sql.uuid(r[1]));
        }).toList();
    }

    @Override
    public void erase(UUID personId, UUID pseudonym) {
        em.createNativeQuery("delete from skill.person_skill_evidence where person_id = ?1").setParameter(1, personId)
                .executeUpdate();
        em.createNativeQuery("delete from skill.person_skill where person_id = ?1").setParameter(1, personId)
                .executeUpdate();
        em.createNativeQuery("update skill.person_skill_evidence set verifier_id = ?2 where verifier_id = ?1")
                .setParameter(1, personId).setParameter(2, pseudonym).executeUpdate();
    }

    private Set<Key> keysOf(UUID contributionId) {
        List<?> rows = em.createNativeQuery("""
                        select person_id, skill_id from skill.person_skill_evidence where contribution_id = ?1""")
                .setParameter(1, contributionId).getResultList();
        Set<Key> keys = new HashSet<>();
        for (Object row : rows) {
            Object[] r = (Object[]) row;
            keys.add(new Key(Sql.uuid(r[0]), Sql.uuid(r[1])));
        }
        return keys;
    }
}
