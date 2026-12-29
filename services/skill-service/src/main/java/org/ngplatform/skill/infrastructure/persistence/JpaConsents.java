package org.ngplatform.skill.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.skill.application.port.Consents;

import java.time.OffsetDateTime;
import java.util.UUID;

/** consent_ref, written with an upsert that keeps the latest change, so late and repeated events are harmless. */
@ApplicationScoped
public class JpaConsents implements Consents {

    private final EntityManager em;

    @Inject
    public JpaConsents(@PersistenceUnit("skill") EntityManager em) {
        this.em = em;
    }

    @Override
    public boolean publicProfile(UUID personId) {
        return !em.createNativeQuery("select 1 from skill.consent_ref where person_id = ?1 and public_profile")
                .setParameter(1, personId).getResultList().isEmpty();
    }

    @Override
    public void save(UUID personId, boolean granted, OffsetDateTime changedAt) {
        em.createNativeQuery("""
                        insert into skill.consent_ref (person_id, public_profile, changed_at) values (?1, ?2, ?3)
                        on conflict (person_id) do update set public_profile = excluded.public_profile,
                          changed_at = excluded.changed_at
                        where skill.consent_ref.changed_at < excluded.changed_at""")
                .setParameter(1, personId).setParameter(2, granted).setParameter(3, changedAt).executeUpdate();
    }

    @Override
    public void forget(UUID personId) {
        em.createNativeQuery("delete from skill.consent_ref where person_id = ?1").setParameter(1, personId)
                .executeUpdate();
    }

    @Override
    public void anonymiseProposals(UUID personId, UUID pseudonym) {
        em.createNativeQuery("update skill.skill_proposal set proposed_by = ?2, note = null where proposed_by = ?1")
                .setParameter(1, personId).setParameter(2, pseudonym).executeUpdate();
        em.createNativeQuery("update skill.skill_proposal set decided_by = ?2 where decided_by = ?1")
                .setParameter(1, personId).setParameter(2, pseudonym).executeUpdate();
    }
}
