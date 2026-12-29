package org.ngplatform.skill.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.skill.application.port.ProposalRepository;
import org.ngplatform.skill.domain.ProposalKind;
import org.ngplatform.skill.domain.ProposalStatus;
import org.ngplatform.skill.domain.SkillProposal;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class JpaProposals implements ProposalRepository {

    private static final String PROPOSAL = """
            select id, proposed_by, name, area_id, kind, alias_of, note, status, decided_by, merged_into, created_at
            from skill.skill_proposal""";

    private final EntityManager em;

    @Inject
    public JpaProposals(@PersistenceUnit("skill") EntityManager em) {
        this.em = em;
    }

    @Override
    public void insert(SkillProposal p) {
        Sql.query(em, """
                        insert into skill.skill_proposal (id, proposed_by, name, area_id, kind, alias_of, note, status,
                          created_at) values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9)""")
                .setParameter(1, p.id()).setParameter(2, p.proposedBy()).setParameter(3, p.name())
                .setParameter(4, p.areaId(), UUID.class).setParameter(5, p.kind().name())
                .setParameter(6, p.aliasOf(), UUID.class).setParameter(7, p.note(), String.class)
                .setParameter(8, p.status().name()).setParameter(9, p.createdAt()).executeUpdate();
    }

    @Override
    public Optional<SkillProposal> findForUpdate(UUID id) {
        return rows(em.createNativeQuery(PROPOSAL + " where id = ?1 for update").setParameter(1, id).getResultList())
                .stream().findFirst();
    }

    @Override
    public void decide(UUID id, ProposalStatus status, UUID decidedBy, UUID mergedInto, String rejectReason,
                       OffsetDateTime decidedAt) {
        Sql.query(em, """
                        update skill.skill_proposal set status = ?2, decided_by = ?3, merged_into = ?4,
                          reject_reason = ?5, decided_at = ?6 where id = ?1""")
                .setParameter(1, id).setParameter(2, status.name()).setParameter(3, decidedBy)
                .setParameter(4, mergedInto, UUID.class).setParameter(5, rejectReason, String.class)
                .setParameter(6, decidedAt).executeUpdate();
    }

    @Override
    public List<SkillProposal> list(ProposalStatus status, UUID after, int limit) {
        JpaTaxonomy.Where w = new JpaTaxonomy.Where();
        w.add("status = ?", status == null ? null : status.name());
        w.add("id > ?", after);
        var q = em.createNativeQuery(PROPOSAL + w.sql() + " order by id limit " + (limit + 1));
        w.bind(q);
        return rows(q.getResultList());
    }

    private static List<SkillProposal> rows(List<?> rows) {
        return rows.stream().map(row -> {
            Object[] r = (Object[]) row;
            return new SkillProposal(Sql.uuid(r[0]), Sql.uuid(r[1]), (String) r[2], Sql.uuid(r[3]),
                    ProposalKind.valueOf((String) r[4]), Sql.uuid(r[5]), (String) r[6],
                    ProposalStatus.valueOf((String) r[7]), Sql.uuid(r[8]), Sql.uuid(r[9]), Sql.time(r[10]));
        }).toList();
    }
}
