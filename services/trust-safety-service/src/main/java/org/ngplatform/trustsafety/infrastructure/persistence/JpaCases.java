package org.ngplatform.trustsafety.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.hibernate.query.NativeQuery;
import org.ngplatform.trustsafety.application.port.Cases;
import org.ngplatform.trustsafety.domain.CaseKind;
import org.ngplatform.trustsafety.domain.CaseOutcome;
import org.ngplatform.trustsafety.domain.CasePriority;
import org.ngplatform.trustsafety.domain.CaseStatus;
import org.ngplatform.trustsafety.domain.ModerationCase;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** trust_safety.moderation_case and case_note, in native SQL. */
@ApplicationScoped
public class JpaCases implements Cases {

    private static final String COLUMNS = "c.id, c.kind, c.status, c.priority, c.subject_type, c.subject_id, "
            + "c.details::text, c.assignee_id, c.outcome, c.reason, c.resolved_by, c.opened_at, c.resolved_at, c.version";
    private static final String RANK = "case %s.priority when 'HIGH' then 0 else 1 end";
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
    };

    private final EntityManager em;
    private final ObjectMapper json;

    @Inject
    public JpaCases(@PersistenceUnit("trust-safety") EntityManager em, ObjectMapper json) {
        this.em = em;
        this.json = json;
    }

    @Override
    public void save(ModerationCase c) {
        Sql.query(em, """
                insert into trust_safety.moderation_case (id, kind, status, priority, subject_type, subject_id, details,
                    assignee_id, outcome, reason, resolved_by, opened_at, resolved_at, version)
                values (?1, ?2, ?3, ?4, ?5, ?6, cast(?7 as jsonb), ?8, ?9, ?10, ?11, ?12, ?13, ?14)
                """).setParameter(1, c.id()).setParameter(2, c.kind().name()).setParameter(3, c.status().name())
                .setParameter(4, c.priority().name()).setParameter(5, c.subjectType()).setParameter(6, c.subjectId())
                .setParameter(7, write(c.details())).setParameter(8, c.assigneeId(), UUID.class)
                .setParameter(9, name(c.outcome()), String.class).setParameter(10, c.reason(), String.class)
                .setParameter(11, c.resolvedBy(), UUID.class).setParameter(12, c.openedAt())
                .setParameter(13, c.resolvedAt(), OffsetDateTime.class).setParameter(14, c.version()).executeUpdate();
    }

    @Override
    public void update(ModerationCase c) {
        Sql.query(em, """
                update trust_safety.moderation_case set status = ?2, assignee_id = ?3, outcome = ?4, reason = ?5,
                    resolved_by = ?6, resolved_at = ?7, version = ?8 where id = ?1
                """).setParameter(1, c.id()).setParameter(2, c.status().name())
                .setParameter(3, c.assigneeId(), UUID.class).setParameter(4, name(c.outcome()), String.class)
                .setParameter(5, c.reason(), String.class).setParameter(6, c.resolvedBy(), UUID.class)
                .setParameter(7, c.resolvedAt(), OffsetDateTime.class).setParameter(8, c.version()).executeUpdate();
    }

    @Override
    public Optional<ModerationCase> find(UUID id) {
        return one("select " + COLUMNS + " from trust_safety.moderation_case c where c.id = ?1", id);
    }

    @Override
    public Optional<ModerationCase> lock(UUID id) {
        return one("select " + COLUMNS + " from trust_safety.moderation_case c where c.id = ?1 for update", id);
    }

    @Override
    public List<ModerationCase> queue(CaseKind kind, CaseStatus status, UUID assigneeId, boolean unassigned,
                                      UUID after, int limit) {
        StringBuilder sql = new StringBuilder("select " + COLUMNS + " from trust_safety.moderation_case c where ");
        sql.append(status == null ? "c.status <> 'RESOLVED'" : "c.status = :status");
        if (kind != null) {
            sql.append(" and c.kind = :kind");
        }
        if (assigneeId != null) {
            sql.append(" and c.assignee_id = :assignee");
        }
        if (unassigned) {
            sql.append(" and c.assignee_id is null");
        }
        if (after != null) {
            sql.append(" and (").append(RANK.formatted("c")).append(", c.id) > (select ")
                    .append(RANK.formatted("p")).append(", p.id from trust_safety.moderation_case p where p.id = :after)");
        }
        sql.append(" order by ").append(RANK.formatted("c")).append(", c.id limit :limit");
        NativeQuery<Object> q = Sql.query(em, sql.toString());
        if (status != null) {
            q.setParameter("status", status.name());
        }
        if (kind != null) {
            q.setParameter("kind", kind.name());
        }
        if (assigneeId != null) {
            q.setParameter("assignee", assigneeId);
        }
        if (after != null) {
            q.setParameter("after", after);
        }
        q.setParameter("limit", limit);
        return q.getResultList().stream().map(r -> map((Object[]) r)).toList();
    }

    @Override
    public void addNote(Note note) {
        Sql.query(em, """
                insert into trust_safety.case_note (id, case_id, author_id, text, created_at) values (?1, ?2, ?3, ?4, ?5)
                """).setParameter(1, note.id()).setParameter(2, note.caseId()).setParameter(3, note.authorId(), UUID.class)
                .setParameter(4, note.text()).setParameter(5, note.createdAt()).executeUpdate();
    }

    @Override
    public List<Note> notes(UUID caseId) {
        return Sql.query(em, """
                select id, case_id, author_id, text, created_at from trust_safety.case_note
                 where case_id = ?1 order by created_at, id
                """).setParameter(1, caseId).getResultList().stream().map(r -> {
            Object[] a = (Object[]) r;
            return new Note(Sql.uuid(a[0]), Sql.uuid(a[1]), Sql.uuid(a[2]), Sql.str(a[3]), Sql.time(a[4]));
        }).toList();
    }

    @Override
    public void erase(UUID personId) {
        Sql.query(em, "update trust_safety.moderation_case set assignee_id = null where assignee_id = ?1")
                .setParameter(1, personId).executeUpdate();
        Sql.query(em, "update trust_safety.moderation_case set resolved_by = null where resolved_by = ?1")
                .setParameter(1, personId).executeUpdate();
        Sql.query(em, "update trust_safety.case_note set author_id = null where author_id = ?1")
                .setParameter(1, personId).executeUpdate();
        Sql.query(em, """
                update trust_safety.moderation_case
                   set details = (select coalesce(jsonb_object_agg(e.key, e.value), '{}'::jsonb)
                                    from jsonb_each(details) e where e.value <> to_jsonb(cast(?1 as text)))
                 where details::text like ?2
                """).setParameter(1, personId.toString()).setParameter(2, "%" + personId + "%").executeUpdate();
    }

    private Optional<ModerationCase> one(String sql, UUID id) {
        return Sql.query(em, sql).setParameter(1, id).getResultList().stream().findFirst()
                .map(r -> map((Object[]) r));
    }

    private ModerationCase map(Object[] a) {
        return new ModerationCase(Sql.uuid(a[0]), CaseKind.valueOf(Sql.str(a[1])), CaseStatus.valueOf(Sql.str(a[2])),
                CasePriority.valueOf(Sql.str(a[3])), Sql.str(a[4]), Sql.uuid(a[5]), read(Sql.str(a[6])), Sql.uuid(a[7]),
                a[8] == null ? null : CaseOutcome.valueOf(Sql.str(a[8])), Sql.str(a[9]), Sql.uuid(a[10]),
                Sql.time(a[11]), Sql.time(a[12]), Sql.longOf(a[13]));
    }

    private String write(Map<String, Object> details) {
        try {
            return json.writeValueAsString(details);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private Map<String, Object> read(String text) {
        try {
            return json.readValue(text, MAP);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String name(Enum<?> e) {
        return e == null ? null : e.name();
    }
}
