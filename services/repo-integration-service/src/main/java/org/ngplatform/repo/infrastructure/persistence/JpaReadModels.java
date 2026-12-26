package org.ngplatform.repo.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.repo.application.port.ReadModels;
import org.ngplatform.repo.domain.ProjectRole;
import org.ngplatform.repo.domain.ProjectState;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** organisation_ref, project_ref and project_member: copies kept from events, written so they can be repeated. */
@ApplicationScoped
public class JpaReadModels implements ReadModels {

    private final EntityManager em;

    @Inject
    public JpaReadModels(@PersistenceUnit("repo") EntityManager em) {
        this.em = em;
    }

    @Override
    public void organisationStatus(UUID organisationId, String status) {
        Sql.query(em, "insert into repo.organisation_ref (organisation_id, status, updated_at) values (?1, ?2, ?3) "
                        + "on conflict (organisation_id) do update set status = excluded.status, "
                        + "updated_at = excluded.updated_at")
                .setParameter(1, organisationId).setParameter(2, status).setParameter(3, OffsetDateTime.now())
                .executeUpdate();
    }

    @Override
    public Optional<String> organisationStatus(UUID organisationId) {
        return Sql.query(em, "select status from repo.organisation_ref where organisation_id = ?1")
                .setParameter(1, organisationId).getResultList().stream().findFirst().map(String.class::cast);
    }

    @Override
    public void projectState(UUID projectId, UUID organisationId, ProjectState state, OffsetDateTime changedAt) {
        Sql.query(em, "insert into repo.project_ref (project_id, organisation_id, state, state_changed_at) "
                        + "values (?1, ?2, ?3, ?4) on conflict (project_id) do update set "
                        + "organisation_id = excluded.organisation_id, state = excluded.state, "
                        + "state_changed_at = excluded.state_changed_at "
                        + "where repo.project_ref.state_changed_at <= excluded.state_changed_at")
                .setParameter(1, projectId).setParameter(2, organisationId, UUID.class)
                .setParameter(3, state.name()).setParameter(4, changedAt).executeUpdate();
    }

    @Override
    public void memberAdded(UUID projectId, UUID organisationId, UUID personId, ProjectRole role) {
        Sql.query(em, "insert into repo.project_member (project_id, person_id, role, organisation_id) "
                        + "values (?1, ?2, ?3, ?4) on conflict (project_id, person_id) do update set "
                        + "role = excluded.role, organisation_id = coalesce(excluded.organisation_id, "
                        + "repo.project_member.organisation_id)")
                .setParameter(1, projectId).setParameter(2, personId).setParameter(3, role.name())
                .setParameter(4, organisationId, UUID.class).executeUpdate();
    }

    @Override
    public void memberRemoved(UUID projectId, UUID personId) {
        Sql.query(em, "delete from repo.project_member where project_id = ?1 and person_id = ?2")
                .setParameter(1, projectId).setParameter(2, personId).executeUpdate();
    }

    @Override
    public Optional<UUID> projectOrganisation(UUID projectId) {
        return Sql.query(em, "select organisation_id from ("
                        + "select organisation_id, 0 as source from repo.project_ref where project_id = ?1 "
                        + "union all select organisation_id, 1 from repo.project_member where project_id = ?1) o "
                        + "where organisation_id is not null order by source limit 1")
                .setParameter(1, projectId).getResultList().stream().findFirst().map(Sql::uuid);
    }

    @Override
    public Optional<ProjectRole> projectRole(UUID projectId, UUID personId) {
        return Sql.query(em, "select role from repo.project_member where project_id = ?1 and person_id = ?2")
                .setParameter(1, projectId).setParameter(2, personId).getResultList().stream().findFirst()
                .map(r -> ProjectRole.valueOf((String) r));
    }
}
