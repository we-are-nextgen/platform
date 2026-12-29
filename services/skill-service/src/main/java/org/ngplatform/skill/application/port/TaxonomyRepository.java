package org.ngplatform.skill.application.port;

import org.ngplatform.skill.domain.JobRole;
import org.ngplatform.skill.domain.Skill;
import org.ngplatform.skill.domain.SkillArea;
import org.ngplatform.skill.domain.SkillType;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Skills, aliases, skill areas and job roles (schema skill). Lists return up to limit + 1 rows after an ID. */
public interface TaxonomyRepository {

    /** Raises the taxonomy version by one and returns it; locks the row until the transaction ends. */
    int nextTaxonomyVersion();

    // ---- areas

    Optional<SkillArea> findArea(UUID id);

    boolean areaCodeExists(String code);

    void insertArea(SkillArea area);

    void updateArea(SkillArea area);

    List<SkillArea> areas(UUID trackId, UUID after, int limit);

    // ---- skills

    Optional<Skill> findSkill(UUID id);

    Map<UUID, Skill> findSkills(Collection<UUID> ids);

    /** The skill whose code or alias equals the name, case ignored, other than the one given (may be null). */
    Optional<UUID> nameOwner(String name, UUID except);

    void insertSkill(Skill skill);

    void updateSkill(Skill skill);

    /** Replaces the skill's aliases. */
    void setAliases(UUID skillId, List<String> aliases);

    void addAlias(UUID skillId, String alias);

    List<Skill> search(String q, UUID areaId, UUID trackId, SkillType type, boolean includeRetired, UUID after,
                       int limit);

    /** Active skills whose code, alias or English name equals the term, case ignored; keyed by the lower-case term. */
    Map<String, Skill> resolve(Collection<String> terms);

    // ---- job roles

    Optional<JobRole> findJobRole(UUID id);

    boolean jobRoleCodeExists(String code);

    void insertJobRole(JobRole role);

    void updateJobRole(JobRole role);

    List<JobRole> jobRoles(UUID trackId, UUID after, int limit);
}
