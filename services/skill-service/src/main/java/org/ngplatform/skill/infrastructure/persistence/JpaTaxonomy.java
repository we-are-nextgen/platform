package org.ngplatform.skill.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.skill.application.port.TaxonomyRepository;
import org.ngplatform.skill.domain.JobRole;
import org.ngplatform.skill.domain.Skill;
import org.ngplatform.skill.domain.SkillArea;
import org.ngplatform.skill.domain.SkillStatus;
import org.ngplatform.skill.domain.SkillType;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** The taxonomy tables of V2__taxonomy_and_levels.sql in plain SQL. */
@ApplicationScoped
public class JpaTaxonomy implements TaxonomyRepository {

    private static final String SKILL = """
            select s.id, s.code, s.area_id, s.type, cast(s.names as text), s.status, s.taxonomy_version, s.esco_uri,
              s.sfia_code, s.version
            from skill.skill s""";
    private static final String AREA = "select id, track_id, code, cast(names as text), version from skill.skill_area";
    private static final String ROLE = "select id, code, track_id, cast(names as text), version from skill.job_role";

    private final EntityManager em;
    private final Clock clock;

    @Inject
    public JpaTaxonomy(@PersistenceUnit("skill") EntityManager em, Clock clock) {
        this.em = em;
        this.clock = clock;
    }

    @Override
    public int nextTaxonomyVersion() {
        Object v = em.createNativeQuery("""
                        update skill.taxonomy set version = version + 1, published_at = ?1 where id = 1
                        returning version""")
                .setParameter(1, OffsetDateTime.now(clock)).getSingleResult();
        return ((Number) v).intValue();
    }

    // ---------- areas

    @Override
    public Optional<SkillArea> findArea(UUID id) {
        return areaRows(em.createNativeQuery(AREA + " where id = ?1").setParameter(1, id).getResultList()).stream()
                .findFirst();
    }

    @Override
    public boolean areaCodeExists(String code) {
        return !em.createNativeQuery("select 1 from skill.skill_area where lower(code) = ?1")
                .setParameter(1, code.toLowerCase(Locale.ROOT)).getResultList().isEmpty();
    }

    @Override
    public void insertArea(SkillArea a) {
        Sql.query(em, """
                        insert into skill.skill_area (id, track_id, code, names, version, created_at)
                        values (?1, ?2, ?3, cast(?4 as jsonb), ?5, ?6)""")
                .setParameter(1, a.id()).setParameter(2, a.trackId(), UUID.class).setParameter(3, a.code())
                .setParameter(4, Json.write(a.names())).setParameter(5, a.version())
                .setParameter(6, OffsetDateTime.now(clock)).executeUpdate();
    }

    @Override
    public void updateArea(SkillArea a) {
        Sql.query(em, """
                        update skill.skill_area set track_id = ?2, names = cast(?3 as jsonb), version = ?4
                        where id = ?1""")
                .setParameter(1, a.id()).setParameter(2, a.trackId(), UUID.class)
                .setParameter(3, Json.write(a.names())).setParameter(4, a.version()).executeUpdate();
    }

    @Override
    public List<SkillArea> areas(UUID trackId, UUID after, int limit) {
        Where w = new Where();
        w.add("track_id = ?", trackId);
        w.add("id > ?", after);
        var q = em.createNativeQuery(AREA + w.sql() + " order by id limit " + (limit + 1));
        w.bind(q);
        return areaRows(q.getResultList());
    }

    // ---------- skills

    @Override
    public Optional<Skill> findSkill(UUID id) {
        return skills(SKILL + " where s.id = ?1", List.of(id)).stream().findFirst();
    }

    @Override
    public Map<UUID, Skill> findSkills(Collection<UUID> ids) {
        Map<UUID, Skill> out = new HashMap<>();
        if (!ids.isEmpty()) {
            skills(SKILL + " where s.id in (?1)", List.of(List.copyOf(ids))).forEach(s -> out.put(s.id(), s));
        }
        return out;
    }

    @Override
    public Optional<UUID> nameOwner(String name, UUID except) {
        String key = name.toLowerCase(Locale.ROOT);
        List<?> rows = Sql.query(em, """
                        select id from skill.skill where lower(code) = ?1 and (cast(?2 as uuid) is null or id <> ?2)
                        union all
                        select skill_id from skill.skill_alias
                        where alias_key = ?1 and (cast(?2 as uuid) is null or skill_id <> ?2)""")
                .setParameter(1, key).setParameter(2, except, UUID.class).getResultList();
        return rows.stream().findFirst().map(Sql::uuid);
    }

    @Override
    public void insertSkill(Skill s) {
        Sql.query(em, """
                        insert into skill.skill (id, code, area_id, type, names, status, taxonomy_version, esco_uri,
                          sfia_code, version, created_at)
                        values (?1, ?2, ?3, ?4, cast(?5 as jsonb), ?6, ?7, ?8, ?9, ?10, ?11)""")
                .setParameter(1, s.id()).setParameter(2, s.code()).setParameter(3, s.areaId())
                .setParameter(4, s.type().name()).setParameter(5, Json.write(s.names()))
                .setParameter(6, s.status().name()).setParameter(7, s.taxonomyVersion())
                .setParameter(8, s.escoUri(), String.class).setParameter(9, s.sfiaCode(), String.class)
                .setParameter(10, s.version()).setParameter(11, OffsetDateTime.now(clock)).executeUpdate();
    }

    @Override
    public void updateSkill(Skill s) {
        Sql.query(em, """
                        update skill.skill set area_id = ?2, names = cast(?3 as jsonb), status = ?4,
                          taxonomy_version = ?5, esco_uri = ?6, sfia_code = ?7, version = ?8
                        where id = ?1""")
                .setParameter(1, s.id()).setParameter(2, s.areaId()).setParameter(3, Json.write(s.names()))
                .setParameter(4, s.status().name()).setParameter(5, s.taxonomyVersion())
                .setParameter(6, s.escoUri(), String.class).setParameter(7, s.sfiaCode(), String.class)
                .setParameter(8, s.version()).executeUpdate();
    }

    @Override
    public void setAliases(UUID skillId, List<String> aliases) {
        em.createNativeQuery("delete from skill.skill_alias where skill_id = ?1").setParameter(1, skillId)
                .executeUpdate();
        aliases.forEach(a -> addAlias(skillId, a));
    }

    @Override
    public void addAlias(UUID skillId, String alias) {
        em.createNativeQuery("insert into skill.skill_alias (alias_key, alias, skill_id) values (?1, ?2, ?3)")
                .setParameter(1, alias.toLowerCase(Locale.ROOT)).setParameter(2, alias).setParameter(3, skillId)
                .executeUpdate();
    }

    @Override
    public List<Skill> search(String q, UUID areaId, UUID trackId, SkillType type, boolean includeRetired,
                              UUID after, int limit) {
        Where w = new Where();
        if (q != null) {
            String pattern = Json.contains(q);
            w.add("(lower(s.code) like ? escape '\\' or lower(s.names ->> 'en') like ? escape '\\'"
                    + " or exists (select 1 from skill.skill_alias x where x.skill_id = s.id"
                    + " and x.alias_key like ? escape '\\'))", pattern, pattern, pattern);
        }
        w.add("s.area_id = ?", areaId);
        if (trackId != null) {
            w.add("s.area_id in (select a.id from skill.skill_area a where a.track_id = ?)", trackId);
        }
        w.add("s.type = ?", type == null ? null : type.name());
        if (!includeRetired) {
            w.add("s.status = ?", SkillStatus.ACTIVE.name());
        }
        w.add("s.id > ?", after);
        return skills(SKILL + w.sql() + " order by s.id limit " + (limit + 1), w.values());
    }

    @Override
    public Map<String, Skill> resolve(Collection<String> terms) {
        Map<String, Skill> out = new LinkedHashMap<>();
        if (terms.isEmpty()) {
            return out;
        }
        List<String> keys = terms.stream().map(t -> t.toLowerCase(Locale.ROOT)).distinct().toList();
        List<Skill> found = skills(SKILL + " " + """
                 where s.status = 'ACTIVE' and (lower(s.code) in (?1) or lower(s.names ->> 'en') in (?1)
                   or s.id in (select x.skill_id from skill.skill_alias x where x.alias_key in (?1)))
                 order by s.id""", List.of(keys));
        for (String key : keys) {
            // a code or an alias names one skill; an English name may be shared, then the first skill wins
            found.stream().filter(s -> s.code().equalsIgnoreCase(key)
                            || s.aliases().stream().anyMatch(a -> a.equalsIgnoreCase(key)))
                    .findFirst()
                    .or(() -> found.stream().filter(s -> key.equalsIgnoreCase(s.names().get("en"))).findFirst())
                    .ifPresent(s -> out.put(key, s));
        }
        return out;
    }

    // ---------- job roles

    @Override
    public Optional<JobRole> findJobRole(UUID id) {
        return roleRows(em.createNativeQuery(ROLE + " where id = ?1").setParameter(1, id).getResultList()).stream()
                .findFirst();
    }

    @Override
    public boolean jobRoleCodeExists(String code) {
        return !em.createNativeQuery("select 1 from skill.job_role where lower(code) = ?1")
                .setParameter(1, code.toLowerCase(Locale.ROOT)).getResultList().isEmpty();
    }

    @Override
    public void insertJobRole(JobRole r) {
        Sql.query(em, """
                        insert into skill.job_role (id, code, track_id, names, version, created_at)
                        values (?1, ?2, ?3, cast(?4 as jsonb), ?5, ?6)""")
                .setParameter(1, r.id()).setParameter(2, r.code()).setParameter(3, r.trackId(), UUID.class)
                .setParameter(4, Json.write(r.names())).setParameter(5, r.version())
                .setParameter(6, OffsetDateTime.now(clock)).executeUpdate();
        roleSkills(r);
    }

    @Override
    public void updateJobRole(JobRole r) {
        Sql.query(em, """
                        update skill.job_role set track_id = ?2, names = cast(?3 as jsonb), version = ?4
                        where id = ?1""")
                .setParameter(1, r.id()).setParameter(2, r.trackId(), UUID.class)
                .setParameter(3, Json.write(r.names())).setParameter(4, r.version()).executeUpdate();
        em.createNativeQuery("delete from skill.job_role_skill where job_role_id = ?1").setParameter(1, r.id())
                .executeUpdate();
        roleSkills(r);
    }

    @Override
    public List<JobRole> jobRoles(UUID trackId, UUID after, int limit) {
        Where w = new Where();
        w.add("track_id = ?", trackId);
        w.add("id > ?", after);
        var q = em.createNativeQuery(ROLE + w.sql() + " order by id limit " + (limit + 1));
        w.bind(q);
        return roleRows(q.getResultList());
    }

    // ---------- rows

    private void roleSkills(JobRole r) {
        for (int i = 0; i < r.skillIds().size(); i++) {
            em.createNativeQuery("insert into skill.job_role_skill (job_role_id, skill_id, position) values (?1, ?2, ?3)")
                    .setParameter(1, r.id()).setParameter(2, r.skillIds().get(i)).setParameter(3, i).executeUpdate();
        }
    }

    private List<Skill> skills(String sql, List<Object> params) {
        var q = em.createNativeQuery(sql);
        for (int i = 0; i < params.size(); i++) {
            q.setParameter(i + 1, params.get(i));
        }
        List<?> rows = q.getResultList();
        List<UUID> ids = rows.stream().map(r -> Sql.uuid(((Object[]) r)[0])).toList();
        Map<UUID, List<String>> aliases = aliases(ids);
        List<Skill> out = new ArrayList<>();
        for (Object row : rows) {
            Object[] r = (Object[]) row;
            UUID id = Sql.uuid(r[0]);
            out.add(new Skill(id, (String) r[1], Sql.uuid(r[2]), SkillType.valueOf((String) r[3]), Json.names(r[4]),
                    SkillStatus.valueOf((String) r[5]), ((Number) r[6]).intValue(), (String) r[7], (String) r[8],
                    aliases.getOrDefault(id, List.of()), ((Number) r[9]).longValue()));
        }
        return out;
    }

    private Map<UUID, List<String>> aliases(List<UUID> skillIds) {
        Map<UUID, List<String>> out = new HashMap<>();
        if (skillIds.isEmpty()) {
            return out;
        }
        for (Object row : em.createNativeQuery("""
                        select skill_id, alias from skill.skill_alias where skill_id in (?1) order by alias_key""")
                .setParameter(1, skillIds).getResultList()) {
            Object[] r = (Object[]) row;
            out.computeIfAbsent(Sql.uuid(r[0]), k -> new ArrayList<>()).add((String) r[1]);
        }
        return out;
    }

    private static List<SkillArea> areaRows(List<?> rows) {
        return rows.stream().map(row -> {
            Object[] r = (Object[]) row;
            return new SkillArea(Sql.uuid(r[0]), Sql.uuid(r[1]), (String) r[2], Json.names(r[3]),
                    ((Number) r[4]).longValue());
        }).toList();
    }

    private List<JobRole> roleRows(List<?> rows) {
        List<JobRole> out = new ArrayList<>();
        for (Object row : rows) {
            Object[] r = (Object[]) row;
            UUID id = Sql.uuid(r[0]);
            List<?> ids = em.createNativeQuery("""
                            select skill_id from skill.job_role_skill where job_role_id = ?1 order by position""")
                    .setParameter(1, id).getResultList();
            List<UUID> skillIds = ids.stream().map(Sql::uuid).toList();
            out.add(new JobRole(id, (String) r[1], Sql.uuid(r[2]), Json.names(r[3]), skillIds,
                    ((Number) r[4]).longValue()));
        }
        return out;
    }

    /** A where clause built from the filters given; null values add no condition. */
    static final class Where {

        private final List<String> conditions = new ArrayList<>();
        private final List<Object> values = new ArrayList<>();

        void add(String condition, Object... args) {
            for (Object a : args) {
                if (a == null) {
                    return;
                }
            }
            String numbered = condition;
            for (Object a : args) {
                values.add(a);
                numbered = numbered.replaceFirst("\\?(?!\\d)", "?" + values.size());
            }
            conditions.add(numbered);
        }

        String sql() {
            return conditions.isEmpty() ? "" : " where " + String.join(" and ", conditions);
        }

        List<Object> values() {
            return values;
        }

        void bind(jakarta.persistence.Query q) {
            for (int i = 0; i < values.size(); i++) {
                q.setParameter(i + 1, values.get(i));
            }
        }
    }
}
