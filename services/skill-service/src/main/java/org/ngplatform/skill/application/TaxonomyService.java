package org.ngplatform.skill.application;

import io.quarkus.cache.CacheResult;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.platform.rest.ETags;
import org.ngplatform.skill.application.events.SkillEvents;
import org.ngplatform.skill.application.port.Cursors;
import org.ngplatform.skill.application.port.Page;
import org.ngplatform.skill.application.port.SkillCaches;
import org.ngplatform.skill.application.port.TaxonomyRepository;
import org.ngplatform.skill.domain.JobRole;
import org.ngplatform.skill.domain.Skill;
import org.ngplatform.skill.domain.SkillArea;
import org.ngplatform.skill.domain.SkillErrors;
import org.ngplatform.skill.domain.SkillStatus;
import org.ngplatform.skill.domain.SkillType;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The taxonomy (LLD 23.4): skill areas, skills with their aliases, and job roles, written by taxonomy curators
 * (areas and job roles decided on #39). Every change to a skill or an alias raises the taxonomy version and
 * publishes TaxonomyVersionPublished; skill.taxonomy is cleared after the change commits.
 */
@ApplicationScoped
public class TaxonomyService {

    private final TaxonomyRepository taxonomy;
    private final Outbox outbox;
    private final SkillCaches caches;
    private final Clock clock;

    @Inject
    public TaxonomyService(TaxonomyRepository taxonomy, @PlatformModule("skill") Outbox outbox, SkillCaches caches,
                           Clock clock) {
        this.taxonomy = taxonomy;
        this.outbox = outbox;
        this.caches = caches;
        this.clock = clock;
    }

    // ---------- skill areas

    @Transactional
    public SkillArea createArea(String code, Map<String, String> names, UUID trackId) {
        String c = code.strip();
        if (taxonomy.areaCodeExists(c)) {
            throw Errors.conflict(SkillErrors.CODE_EXISTS, "Skill area code %s is in use".formatted(c));
        }
        SkillArea area = new SkillArea(Ids.newId(), trackId, c, Validation.names("names", names), 0);
        taxonomy.insertArea(area);
        caches.evictTaxonomyAfterCommit();
        return area;
    }

    @Transactional
    public SkillArea area(UUID id) {
        return taxonomy.findArea(id).orElseThrow(() -> areaNotFound(id));
    }

    @Transactional
    public SkillArea updateArea(UUID id, String ifMatch, Map<String, String> names, UUID trackId) {
        SkillArea area = area(id);
        ETags.requireMatch(ifMatch, area.version());
        SkillArea changed = new SkillArea(id, trackId != null ? trackId : area.trackId(), area.code(),
                names != null ? Validation.names("names", names) : area.names(), area.version() + 1);
        taxonomy.updateArea(changed);
        caches.evictTaxonomyAfterCommit();
        return changed;
    }

    @Transactional
    public Page<SkillArea> areas(UUID trackId, String cursor, Integer limit) {
        int n = Cursors.limit(limit);
        return Cursors.page(taxonomy.areas(trackId, Cursors.decode(cursor), n), n, SkillArea::id);
    }

    // ---------- skills

    @Transactional
    public Skill createSkill(String code, UUID areaId, SkillType type, Map<String, String> names, String escoUri,
                             String sfiaCode, List<String> aliases) {
        requireArea("areaId", areaId);
        String c = code.strip();
        List<String> as = Validation.aliases(aliases);
        requireFree(c, null);
        as.forEach(a -> requireFree(a, null));
        int version = taxonomy.nextTaxonomyVersion();
        Skill skill = new Skill(Ids.newId(), c, areaId, type, Validation.names("names", names), SkillStatus.ACTIVE,
                version, escoUri, sfiaCode, as, 0);
        taxonomy.insertSkill(skill);
        taxonomy.setAliases(skill.id(), as);
        published(skill);
        return skill;
    }

    /** Public read, cached in skill.taxonomy. REQUIRES_NEW: the cache may call this on another thread. */
    @CacheResult(cacheName = SkillCaches.TAXONOMY)
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public Skill skill(UUID id) {
        return taxonomy.findSkill(id).orElseThrow(() -> skillNotFound(id));
    }

    @Transactional
    public Skill updateSkill(UUID id, String ifMatch, UUID areaId, Map<String, String> names, String escoUri,
                             String sfiaCode, List<String> aliases) {
        Skill skill = taxonomy.findSkill(id).orElseThrow(() -> skillNotFound(id));
        ETags.requireMatch(ifMatch, skill.version());
        if (skill.retired()) {
            throw Errors.conflict(SkillErrors.SKILL_RETIRED, "Skill %s is retired".formatted(skill.code()));
        }
        if (areaId != null) {
            requireArea("areaId", areaId);
        }
        List<String> as = aliases != null ? Validation.aliases(aliases) : skill.aliases();
        if (aliases != null) {
            as.forEach(a -> requireFree(a, id));
        }
        int version = taxonomy.nextTaxonomyVersion();
        Skill changed = new Skill(id, skill.code(), areaId != null ? areaId : skill.areaId(), skill.type(),
                names != null ? Validation.names("names", names) : skill.names(), skill.status(), version,
                escoUri != null ? escoUri : skill.escoUri(), sfiaCode != null ? sfiaCode : skill.sfiaCode(), as,
                skill.version() + 1);
        taxonomy.updateSkill(changed);
        if (aliases != null) {
            taxonomy.setAliases(id, as);
        }
        published(changed);
        return changed;
    }

    @Transactional
    public Skill retireSkill(UUID id) {
        Skill skill = taxonomy.findSkill(id).orElseThrow(() -> skillNotFound(id));
        if (skill.retired()) {
            throw Errors.conflict(SkillErrors.SKILL_RETIRED, "Skill %s is already retired".formatted(skill.code()));
        }
        int version = taxonomy.nextTaxonomyVersion();
        Skill retired = new Skill(id, skill.code(), skill.areaId(), skill.type(), skill.names(), SkillStatus.RETIRED,
                version, skill.escoUri(), skill.sfiaCode(), skill.aliases(), skill.version() + 1);
        taxonomy.updateSkill(retired);
        outbox.publish(SkillEvents.RETIRED, id, new SkillEvents.SkillRetired(id, skill.code(), version));
        versionPublished(version, id);
        return retired;
    }

    /** Adds an alias to a skill (a merged proposal); ALIAS_EXISTS when the name is taken. */
    @Transactional(Transactional.TxType.MANDATORY)
    public Skill addAlias(UUID skillId, String alias) {
        Skill skill = taxonomy.findSkill(skillId).orElseThrow(() -> skillNotFound(skillId));
        String a = alias.strip();
        requireFree(a, null);
        int version = taxonomy.nextTaxonomyVersion();
        List<String> aliases = new ArrayList<>(skill.aliases());
        aliases.add(a);
        Skill changed = new Skill(skillId, skill.code(), skill.areaId(), skill.type(), skill.names(), skill.status(),
                version, skill.escoUri(), skill.sfiaCode(), aliases, skill.version() + 1);
        taxonomy.updateSkill(changed);
        taxonomy.addAlias(skillId, a);
        versionPublished(version, skillId);
        return changed;
    }

    @Transactional
    public Page<Skill> search(String q, UUID areaId, UUID trackId, SkillType type, Boolean includeRetired,
                              String cursor, Integer limit) {
        int n = Cursors.limit(limit);
        String query = q == null || q.isBlank() ? null : q.strip();
        return Cursors.page(taxonomy.search(query, areaId, trackId, type, Boolean.TRUE.equals(includeRetired),
                Cursors.decode(cursor), n), n, Skill::id);
    }

    /** Free-text terms and aliases to skill IDs (internal); a term with no match comes back without an ID. */
    @Transactional
    public List<Views.ResolvedTerm> resolve(List<String> terms) {
        List<String> clean = terms.stream().filter(t -> t != null && !t.isBlank()).map(String::strip).toList();
        Map<String, Skill> found = taxonomy.resolve(new LinkedHashSet<>(clean));
        return clean.stream().map(t -> {
            Skill s = found.get(t.toLowerCase(Locale.ROOT));
            return s == null ? new Views.ResolvedTerm(t, null, null) : new Views.ResolvedTerm(t, s.id(), s.code());
        }).toList();
    }

    // ---------- job roles

    @Transactional
    public JobRole createJobRole(String code, Map<String, String> names, UUID trackId, List<UUID> skillIds) {
        String c = code.strip();
        if (taxonomy.jobRoleCodeExists(c)) {
            throw Errors.conflict(SkillErrors.CODE_EXISTS, "Job role code %s is in use".formatted(c));
        }
        JobRole role = new JobRole(Ids.newId(), c, trackId, Validation.names("names", names),
                activeSkills(skillIds), 0);
        taxonomy.insertJobRole(role);
        caches.evictTaxonomyAfterCommit();
        return role;
    }

    @Transactional
    public JobRole jobRole(UUID id) {
        return taxonomy.findJobRole(id).orElseThrow(() -> jobRoleNotFound(id));
    }

    @Transactional
    public JobRole updateJobRole(UUID id, String ifMatch, Map<String, String> names, UUID trackId,
                                 List<UUID> skillIds) {
        JobRole role = jobRole(id);
        ETags.requireMatch(ifMatch, role.version());
        JobRole changed = new JobRole(id, role.code(), trackId != null ? trackId : role.trackId(),
                names != null ? Validation.names("names", names) : role.names(),
                skillIds != null ? activeSkills(skillIds) : role.skillIds(), role.version() + 1);
        taxonomy.updateJobRole(changed);
        caches.evictTaxonomyAfterCommit();
        return changed;
    }

    @Transactional
    public Page<JobRole> jobRoles(UUID trackId, String cursor, Integer limit) {
        int n = Cursors.limit(limit);
        return Cursors.page(taxonomy.jobRoles(trackId, Cursors.decode(cursor), n), n, JobRole::id);
    }

    // ---------- shared checks

    /** The skills, in the order given without repeats; SKILL_NOT_FOUND or SKILL_RETIRED for any that cannot be used. */
    List<UUID> activeSkills(List<UUID> skillIds) {
        List<UUID> ids = List.copyOf(new LinkedHashSet<>(skillIds));
        Map<UUID, Skill> found = taxonomy.findSkills(ids);
        for (UUID id : ids) {
            Skill s = found.get(id);
            if (s == null) {
                throw skillNotFound(id);
            }
            if (s.retired()) {
                throw Errors.conflict(SkillErrors.SKILL_RETIRED, "Skill %s is retired".formatted(s.code()));
            }
        }
        return ids;
    }

    /** ALIAS_EXISTS when the name is already a skill code or an alias of another skill. */
    void requireFree(String name, UUID except) {
        taxonomy.nameOwner(name, except).ifPresent(owner -> {
            throw Errors.conflict(SkillErrors.ALIAS_EXISTS, "%s is already a skill or an alias".formatted(name));
        });
    }

    void requireArea(String field, UUID areaId) {
        if (taxonomy.findArea(areaId).isEmpty()) {
            throw Validation.invalid(field, "NOT_FOUND", "No skill area with this ID");
        }
    }

    private void published(Skill skill) {
        outbox.publish(SkillEvents.PUBLISHED, skill.id(), new SkillEvents.SkillPublished(skill.id(), skill.code(),
                skill.areaId(), skill.type().name(), skill.taxonomyVersion()));
        versionPublished(skill.taxonomyVersion(), skill.id());
    }

    private void versionPublished(int version, UUID skillId) {
        outbox.publish(SkillEvents.TAXONOMY_VERSION_PUBLISHED, null, new SkillEvents.TaxonomyVersionPublished(
                version, OffsetDateTime.now(clock), List.of(skillId)));
        caches.evictTaxonomyAfterCommit();
    }

    static RuntimeException skillNotFound(UUID id) {
        return Errors.notFound(SkillErrors.SKILL_NOT_FOUND, "No skill %s".formatted(id));
    }

    private static RuntimeException areaNotFound(UUID id) {
        return Errors.notFound(SkillErrors.SKILL_AREA_NOT_FOUND, "No skill area %s".formatted(id));
    }

    private static RuntimeException jobRoleNotFound(UUID id) {
        return Errors.notFound(SkillErrors.JOB_ROLE_NOT_FOUND, "No job role %s".formatted(id));
    }
}
