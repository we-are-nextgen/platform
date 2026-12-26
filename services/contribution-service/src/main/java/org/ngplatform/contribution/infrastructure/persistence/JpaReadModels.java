package org.ngplatform.contribution.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.contribution.application.port.OrganisationDirectory;
import org.ngplatform.contribution.application.port.PeopleDirectory;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * The read models of other services' data (V2__read_models.sql), written with upserts so that redelivered and
 * late events are harmless. They are read by the integrity rules; plain rows, no aggregates.
 */
@ApplicationScoped
public class JpaReadModels implements PeopleDirectory, OrganisationDirectory {

    private final EntityManager em;
    private final Clock clock;

    @Inject
    public JpaReadModels(@PersistenceUnit("contribution") EntityManager em, Clock clock) {
        this.em = em;
        this.clock = clock;
    }

    // ---------- people

    @Override
    public boolean consented(UUID personId, String type) {
        return !em.createNativeQuery("""
                        select 1 from contribution.consent_ref where person_id = ?1 and type = ?2 and granted""")
                .setParameter(1, personId).setParameter(2, type).getResultList().isEmpty();
    }

    @Override
    public void saveConsent(UUID personId, String type, boolean granted, OffsetDateTime changedAt) {
        em.createNativeQuery("""
                        insert into contribution.consent_ref (person_id, type, granted, changed_at) values (?1, ?2, ?3, ?4)
                        on conflict (person_id, type) do update set granted = excluded.granted,
                          changed_at = excluded.changed_at
                        where contribution.consent_ref.changed_at < excluded.changed_at""")
                .setParameter(1, personId).setParameter(2, type).setParameter(3, granted).setParameter(4, changedAt)
                .executeUpdate();
    }

    @Override
    public void saveOrganisationMembership(UUID organisationId, UUID personId, String role, String status) {
        em.createNativeQuery("""
                        insert into contribution.organisation_member_ref (organisation_id, person_id, role, status, updated_at)
                        values (?1, ?2, ?3, ?4, ?5)
                        on conflict (organisation_id, person_id) do update set role = excluded.role,
                          status = excluded.status, updated_at = excluded.updated_at""")
                .setParameter(1, organisationId).setParameter(2, personId).setParameter(3, role)
                .setParameter(4, status).setParameter(5, now()).executeUpdate();
    }

    @Override
    public void saveSkillLevel(UUID personId, UUID skillId, String level) {
        em.createNativeQuery("""
                        insert into contribution.skill_level_ref (person_id, skill_id, level, updated_at)
                        values (?1, ?2, ?3, ?4)
                        on conflict (person_id, skill_id) do update set level = excluded.level,
                          updated_at = excluded.updated_at""")
                .setParameter(1, personId).setParameter(2, skillId).setParameter(3, level).setParameter(4, now())
                .executeUpdate();
    }

    @Override
    public void saveSanction(UUID sanctionId, String subjectType, UUID subjectId, String type, boolean active,
                             OffsetDateTime until) {
        em.createNativeQuery("""
                        insert into contribution.sanction_ref (sanction_id, subject_type, subject_id, type, active, until,
                          updated_at) values (?1, ?2, ?3, ?4, ?5, ?6, ?7)
                        on conflict (sanction_id) do update set active = excluded.active,
                          until = coalesce(excluded.until, contribution.sanction_ref.until),
                          updated_at = excluded.updated_at""")
                .setParameter(1, sanctionId).setParameter(2, subjectType).setParameter(3, subjectId)
                .setParameter(4, type).setParameter(5, active).setParameter(6, until).setParameter(7, now())
                .executeUpdate();
    }

    @Override
    public void forget(UUID personId) {
        for (String table : new String[] {"consent_ref", "skill_level_ref", "organisation_member_ref",
                "project_member_ref"}) {
            em.createNativeQuery("delete from contribution." + table + " where person_id = ?1")
                    .setParameter(1, personId).executeUpdate();
        }
        em.createNativeQuery("delete from contribution.sanction_ref where subject_type = 'PERSON' and subject_id = ?1")
                .setParameter(1, personId).executeUpdate();
    }

    // ---------- organisations and funding

    @Override
    public void saveOrganisation(UUID organisationId, String type, String status) {
        em.createNativeQuery("""
                        insert into contribution.organisation_ref (organisation_id, type, status, updated_at)
                        values (?1, ?2, ?3, ?4)
                        on conflict (organisation_id) do update set type = coalesce(excluded.type,
                          contribution.organisation_ref.type), status = excluded.status, updated_at = excluded.updated_at""")
                .setParameter(1, organisationId).setParameter(2, type).setParameter(3, status)
                .setParameter(4, now()).executeUpdate();
    }

    @Override
    public void saveFunding(UUID commitmentId, UUID projectId, UUID rewardOfferId, UUID funderOrganisationId,
                            boolean active) {
        em.createNativeQuery("""
                        insert into contribution.funding_ref (commitment_id, project_id, reward_offer_id,
                          funder_organisation_id, active, updated_at) values (?1, ?2, ?3, ?4, ?5, ?6)
                        on conflict (commitment_id) do update set active = excluded.active,
                          updated_at = excluded.updated_at""")
                .setParameter(1, commitmentId).setParameter(2, projectId).setParameter(3, rewardOfferId)
                .setParameter(4, funderOrganisationId).setParameter(5, active).setParameter(6, now())
                .executeUpdate();
    }

    @Override
    public void withdrawFunding(UUID commitmentId) {
        em.createNativeQuery("""
                        update contribution.funding_ref set active = false, updated_at = ?2 where commitment_id = ?1""")
                .setParameter(1, commitmentId).setParameter(2, now()).executeUpdate();
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }
}
