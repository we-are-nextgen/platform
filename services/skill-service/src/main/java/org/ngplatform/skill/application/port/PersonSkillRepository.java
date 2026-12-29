package org.ngplatform.skill.application.port;

import org.ngplatform.skill.application.Views;
import org.ngplatform.skill.domain.LevelEvidence;
import org.ngplatform.skill.domain.PersonSkill;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** person_skill and person_skill_evidence. */
public interface PersonSkillRepository {

    /** A person and a skill whose level may have to be recomputed. */
    record Key(UUID personId, UUID skillId) {
    }

    /** Locks the row, if any, so concurrent events for one person and skill are applied one after the other. */
    Optional<PersonSkill> findForUpdate(UUID personId, UUID skillId);

    void save(PersonSkill skill, OffsetDateTime now);

    void delete(UUID personId, UUID skillId);

    Set<UUID> declared(UUID personId);

    Views.PersonSkills list(UUID personId);

    List<LevelEvidence> evidence(UUID personId, UUID skillId);

    /** Replaces the contribution's evidence with one row per confirmed skill; returns the keys before and after. */
    Set<Key> replaceEvidence(UUID contributionId, UUID personId, Set<UUID> skillIds, UUID verifierId, int level,
                             String contributionType, boolean counts, OffsetDateTime attestedAt);

    /** Removes the contribution's evidence; returns the keys it had. */
    Set<Key> removeEvidence(UUID contributionId);

    /** Lets the contribution's evidence count; returns the keys it has. */
    Set<Key> countEvidence(UUID contributionId);

    /** Levels not yet dated whose last evidence is before the cutoff, at most limit. */
    List<Key> becomingDated(OffsetDateTime cutoff, int limit);

    /**
     * Erasure: removes the person's levels and evidence, and replaces them as a verifier with the pseudonym so that
     * other people's distinct-verifier counts stay.
     */
    void erase(UUID personId, UUID pseudonym);
}
