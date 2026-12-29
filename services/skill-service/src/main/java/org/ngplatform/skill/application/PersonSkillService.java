package org.ngplatform.skill.application;

import io.quarkus.cache.CacheResult;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.skill.application.port.Caller;
import org.ngplatform.skill.application.port.Consents;
import org.ngplatform.skill.application.port.PersonSkillRepository;
import org.ngplatform.skill.application.port.SkillCaches;
import org.ngplatform.skill.application.port.TaxonomyRepository;
import org.ngplatform.skill.domain.Skill;
import org.ngplatform.skill.domain.SkillErrors;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A person's skills: the ones they declared and the levels their evidence gives them (LLD 23.4). The full list is
 * cached in skill.person-skills; the public view shows Demonstrated and above, and only with PUBLIC_PROFILE.
 */
@ApplicationScoped
public class PersonSkillService {

    private final PersonSkillRepository people;
    private final TaxonomyRepository taxonomy;
    private final Consents consents;
    private final LevelService levels;
    private final SkillConfig config;

    @Inject
    public PersonSkillService(PersonSkillRepository people, TaxonomyRepository taxonomy, Consents consents,
                              LevelService levels, SkillConfig config) {
        this.people = people;
        this.taxonomy = taxonomy;
        this.consents = consents;
        this.levels = levels;
        this.config = config;
    }

    /** Every level, for verifier eligibility and matching (internal). REQUIRES_NEW: see CLAUDE.md, caches. */
    @CacheResult(cacheName = SkillCaches.PERSON_SKILLS)
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public Views.PersonSkills all(UUID personId) {
        return people.list(personId);
    }

    public Views.PersonSkills mine(Caller caller) {
        return all(caller.personId());
    }

    /** Public: Demonstrated and above while the person grants PUBLIC_PROFILE; otherwise an empty list. */
    @Transactional
    public Views.PersonSkills publicView(UUID personId) {
        if (!consents.publicProfile(personId)) {
            return new Views.PersonSkills(personId, List.of());
        }
        return all(personId).publicOnly();
    }

    /**
     * Replaces the caller's declared skills. Skills newly declared must be active; one declared before and retired
     * since may stay. At most skill.max-declared.
     */
    @Transactional
    public Views.PersonSkills setDeclared(Caller caller, List<UUID> skillIds) {
        UUID personId = caller.personId();
        Set<UUID> wanted = new LinkedHashSet<>(skillIds);
        if (wanted.size() > config.maxDeclared()) {
            throw Errors.unprocessable(SkillErrors.TOO_MANY_DECLARED_SKILLS,
                    "At most %d declared skills".formatted(config.maxDeclared()));
        }
        Set<UUID> before = people.declared(personId);
        Map<UUID, Skill> found = taxonomy.findSkills(wanted);
        for (UUID id : wanted) {
            Skill s = found.get(id);
            if (s == null) {
                throw TaxonomyService.skillNotFound(id);
            }
            if (s.retired() && !before.contains(id)) {
                throw Errors.conflict(SkillErrors.SKILL_RETIRED, "Skill %s is retired".formatted(s.code()));
            }
        }
        Set<UUID> changed = new HashSet<>(before);
        changed.addAll(wanted);
        for (UUID skillId : changed) {
            boolean declared = wanted.contains(skillId);
            if (declared != before.contains(skillId)) {
                levels.recompute(personId, skillId, declared);
            }
        }
        return people.list(personId);
    }
}
