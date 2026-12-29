package org.ngplatform.reward.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.reward.application.port.Projects;
import org.ngplatform.reward.domain.RewardOffer;
import org.ngplatform.reward.domain.RewardType;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Read models of project-service events (#45) in schema reward. */
@ApplicationScoped
public class JpaProjects implements Projects {

    private final EntityManager em;

    @Inject
    public JpaProjects(@PersistenceUnit("reward") EntityManager em) {
        this.em = em;
    }

    @Override
    public void offerAdded(RewardOffer o) {
        Sql.query(em, """
                insert into reward.reward_offer (id, project_id, organisation_id, milestone_id, type,
                    funder_organisation_id, quantity, removed)
                values (?1, ?2, ?3, ?4, ?5, ?6, ?7, false)
                on conflict (id) do update set milestone_id = excluded.milestone_id, type = excluded.type,
                    funder_organisation_id = excluded.funder_organisation_id, quantity = excluded.quantity
                """).setParameter(1, o.id()).setParameter(2, o.projectId()).setParameter(3, o.organisationId())
                .setParameter(4, o.milestoneId(), UUID.class).setParameter(5, o.type().name())
                .setParameter(6, o.funderOrganisationId()).setParameter(7, o.quantity()).executeUpdate();
    }

    @Override
    public void offerRemoved(UUID offerId) {
        Sql.query(em, "update reward.reward_offer set removed = true where id = ?1").setParameter(1, offerId)
                .executeUpdate();
    }

    @Override
    public Optional<RewardOffer> offer(UUID offerId) {
        return Sql.query(em, """
                select id, project_id, organisation_id, milestone_id, type, funder_organisation_id, quantity, removed
                  from reward.reward_offer where id = ?1
                """).setParameter(1, offerId).getResultList().stream().findFirst().map(row -> {
                    Object[] r = (Object[]) row;
                    return new RewardOffer(Sql.uuid(r[0]), Sql.uuid(r[1]), Sql.uuid(r[2]), Sql.uuid(r[3]),
                            RewardType.valueOf(Sql.str(r[4])), Sql.uuid(r[5]), Sql.intOf(r[6]),
                            Boolean.TRUE.equals(r[7]));
                });
    }

    @Override
    public void memberAdded(UUID projectId, UUID personId, String role) {
        Sql.query(em, """
                insert into reward.project_member (project_id, person_id, role) values (?1, ?2, ?3)
                on conflict (project_id, person_id) do update set role = excluded.role
                """).setParameter(1, projectId).setParameter(2, personId).setParameter(3, role).executeUpdate();
    }

    @Override
    public void memberRemoved(UUID projectId, UUID personId) {
        Sql.query(em, "delete from reward.project_member where project_id = ?1 and person_id = ?2")
                .setParameter(1, projectId).setParameter(2, personId).executeUpdate();
    }

    @Override
    public boolean isOwner(UUID projectId, UUID personId) {
        return !Sql.query(em, """
                select 1 from reward.project_member where project_id = ?1 and person_id = ?2 and role = 'OWNER'
                """).setParameter(1, projectId).setParameter(2, personId).getResultList().isEmpty();
    }

    @Override
    public void state(UUID projectId, UUID organisationId, String status, OffsetDateTime at) {
        Sql.query(em, """
                insert into reward.project_ref (project_id, organisation_id, status, updated_at)
                values (?1, ?2, ?3, ?4)
                on conflict (project_id) do update set status = excluded.status, updated_at = excluded.updated_at
                """).setParameter(1, projectId).setParameter(2, organisationId).setParameter(3, status)
                .setParameter(4, at).executeUpdate();
    }

    @Override
    public Optional<String> status(UUID projectId) {
        return Sql.query(em, "select status from reward.project_ref where project_id = ?1").setParameter(1, projectId)
                .getResultList().stream().findFirst().map(Sql::str);
    }

    @Override
    public void erase(UUID personId) {
        Sql.query(em, "delete from reward.project_member where person_id = ?1").setParameter(1, personId)
                .executeUpdate();
    }
}
