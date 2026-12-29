package org.ngplatform.skill.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.skill.application.events.SkillEvents;
import org.ngplatform.skill.application.port.Consents;
import org.ngplatform.skill.application.port.PersonSkillRepository;
import org.ngplatform.skill.application.port.PersonSkillRepository.Key;
import org.ngplatform.skill.application.port.SkillCaches;
import org.ngplatform.skill.application.port.TaxonomyRepository;
import org.ngplatform.skill.domain.LevelRules;
import org.ngplatform.skill.domain.PersonSkill;
import org.ngplatform.skill.domain.SkillLevel;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Levels from contribution events (LLD 23.4). Each event changes the evidence, then every affected person and skill
 * is recomputed; a change in level, dated flag or counts publishes SkillLevelChanged and clears the person's cache.
 * <ul>
 *   <li>ContributionAttested: one evidence row per confirmed skill; it counts unless countsForSkills is false
 *       (a reciprocity flag), until IntegrityFlagCleared</li>
 *   <li>ContributionRejected, ContributionWithdrawn, and a ContributionDisputeResolved that leaves the contribution
 *       other than VERIFIED: the evidence is removed and the level recalculated downwards</li>
 * </ul>
 * Skills an attestation names that the taxonomy does not know are skipped and logged: contribution-service does not
 * check skill IDs, and one unknown ID must not lose the levels of the others. Retired skills still count.
 * <p>
 * A level that falls away entirely (no counting evidence, not declared) is reported as DECLARED with no counts, so
 * consumers such as contribution-service's verifier eligibility drop it.
 */
@ApplicationScoped
public class LevelService {

    private static final Logger LOG = Logger.getLogger(LevelService.class);

    private final PersonSkillRepository people;
    private final TaxonomyRepository taxonomy;
    private final Consents consents;
    private final Outbox outbox;
    private final SkillCaches caches;
    private final SkillConfig config;
    private final Clock clock;

    @Inject
    public LevelService(PersonSkillRepository people, TaxonomyRepository taxonomy, Consents consents,
                        @PlatformModule("skill") Outbox outbox, SkillCaches caches, SkillConfig config, Clock clock) {
        this.people = people;
        this.taxonomy = taxonomy;
        this.consents = consents;
        this.outbox = outbox;
        this.caches = caches;
        this.config = config;
        this.clock = clock;
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public void attested(UUID contributionId, UUID contributorId, UUID verifierId, String type, int level,
                         List<UUID> confirmedSkillIds, boolean countsForSkills, OffsetDateTime attestedAt) {
        Set<UUID> named = new HashSet<>(confirmedSkillIds);
        Set<UUID> known = new HashSet<>(taxonomy.findSkills(named).keySet());
        if (known.size() < named.size()) {
            Set<UUID> unknown = new HashSet<>(named);
            unknown.removeAll(known);
            LOG.warnf("Contribution %s names skills the taxonomy does not know; skipped: %s", contributionId, unknown);
        }
        recompute(people.replaceEvidence(contributionId, contributorId, known, verifierId, level, type,
                countsForSkills, attestedAt));
    }

    /** Rejected, withdrawn, or a dispute that took the verification away. */
    @Transactional(Transactional.TxType.MANDATORY)
    public void noLongerVerified(UUID contributionId) {
        recompute(people.removeEvidence(contributionId));
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public void disputeResolved(UUID contributionId, String outcome, String status) {
        if ("UPHELD".equals(outcome) && !"VERIFIED".equals(status)) {
            noLongerVerified(contributionId);
        }
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public void flagCleared(UUID contributionId) {
        recompute(people.countEvidence(contributionId));
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public void consentChanged(UUID personId, String type, boolean granted, OffsetDateTime changedAt) {
        if ("PUBLIC_PROFILE".equals(type)) {
            consents.save(personId, granted, changedAt);
        }
    }

    /**
     * Erasure: the person's levels, evidence, consent and authorship go; as a verifier they become a pseudonym, so
     * other people keep their levels. No SkillLevelChanged: every consumer erases the person itself.
     */
    @Transactional(Transactional.TxType.MANDATORY)
    public void personErased(UUID personId, UUID pseudonym) {
        people.erase(personId, pseudonym);
        consents.forget(personId);
        consents.anonymiseProposals(personId, pseudonym);
        caches.evictPersonAfterCommit(personId);
    }

    /** Marks levels whose last evidence is older than skill.levels.dated-after; returns how many changed. */
    @Transactional
    public int markDated(int batch) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        OffsetDateTime cutoff = now.minus(config.levels().datedAfter());
        List<Key> due = people.becomingDated(cutoff, batch);
        recompute(new HashSet<>(due));
        return due.size();
    }

    /** Recomputes one person and skill with the declared flag given (declared skills). */
    @Transactional(Transactional.TxType.MANDATORY)
    public void recompute(UUID personId, UUID skillId, boolean declared) {
        apply(personId, skillId, Optional.of(declared));
    }

    private void recompute(Set<Key> keys) {
        keys.forEach(k -> apply(k.personId(), k.skillId(), Optional.empty()));
    }

    private void apply(UUID personId, UUID skillId, Optional<Boolean> declaredOverride) {
        Optional<PersonSkill> before = people.findForUpdate(personId, skillId);
        boolean declared = declaredOverride.orElse(before.map(PersonSkill::declared).orElse(false));
        LevelRules rules = config.rules();
        OffsetDateTime now = OffsetDateTime.now(clock);
        Optional<PersonSkill> after = rules.compute(personId, skillId, declared, people.evidence(personId, skillId),
                now);
        if (after.isPresent()) {
            people.save(after.get(), now);
        } else if (before.isPresent()) {
            people.delete(personId, skillId);
        }
        if (before.isEmpty() && after.isEmpty()) {
            return;
        }
        caches.evictPersonAfterCommit(personId);
        PersonSkill b = before.orElse(null);
        if (after.isPresent()) {
            PersonSkill a = after.get();
            if (!a.sameReportedState(b)) {
                publish(personId, skillId, b == null ? null : b.level().name(), a.level().name(), a.dated(),
                        a.verifiedCount(), a.distinctVerifiers());
            }
        } else if (b.level() != SkillLevel.DECLARED) {
            publish(personId, skillId, b.level().name(), SkillLevel.DECLARED.name(), false, 0, 0);
        }
    }

    private void publish(UUID personId, UUID skillId, String from, String to, boolean dated, int verified,
                         int verifiers) {
        LOG.debugf("Skill level of %s in %s: %s -> %s", personId, skillId, from, to);
        outbox.publish(SkillEvents.LEVEL_CHANGED, personId,
                new SkillEvents.SkillLevelChanged(personId, skillId, from, to, dated, verified, verifiers));
    }
}
