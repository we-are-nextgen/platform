package org.ngplatform.contribution.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.contribution.application.events.ContributionEvents;
import org.ngplatform.contribution.application.port.AttestationRepository;
import org.ngplatform.contribution.application.port.AttestationRepository.Reciprocity;
import org.ngplatform.contribution.application.port.Caller;
import org.ngplatform.contribution.application.port.ContributionRepository;
import org.ngplatform.contribution.application.port.EligibilityCache;
import org.ngplatform.contribution.application.port.IdempotencyStore;
import org.ngplatform.contribution.application.port.IntegrityFlagRepository;
import org.ngplatform.contribution.application.port.OrganisationDirectory;
import org.ngplatform.contribution.application.port.PeopleDirectory;
import org.ngplatform.contribution.application.port.ProjectDirectory;
import org.ngplatform.contribution.application.port.SummaryCache;
import org.ngplatform.contribution.domain.Attestation;
import org.ngplatform.contribution.domain.AttestationDecision;
import org.ngplatform.contribution.domain.AttestationRules;
import org.ngplatform.contribution.domain.AttestationRules.VerifierFacts;
import org.ngplatform.contribution.domain.Contribution;
import org.ngplatform.contribution.domain.ContributionErrors;
import org.ngplatform.contribution.domain.ContributionVersion;
import org.ngplatform.contribution.domain.Evidence;
import org.ngplatform.contribution.domain.IntegrityFlag;
import org.ngplatform.contribution.domain.IntegrityFlagKind;
import org.ngplatform.contribution.domain.ProjectSnapshot;
import org.ngplatform.contribution.domain.VerifierBasis;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.PlatformException;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * A verifier's decision on a contribution (LLD 23.3): ATTEST, REJECT or REQUEST_CHANGES, with the verifier
 * eligibility and integrity rules of {@link AttestationRules}. Sponsor independence is checked per project
 * (decided 2026-12-26): RewardCommitted names the project, not the milestone.
 */
@ApplicationScoped
public class AttestationService {

    static final String ATTEST_OPERATION = "attestContribution";
    /** Sanctions that stop a person from verifying. */
    static final Set<String> VERIFIER_SANCTIONS = Set.of("LEVEL_CAP", "REMOVAL");
    /** Sanctions on the contributor, the project or its organisation that cap contributions at level 1. */
    static final Set<String> CAP_SANCTIONS = Set.of("LEVEL_CAP", "PROJECT_SUSPENSION");
    static final int REASON_LENGTH = 200;

    private final ContributionRepository contributions;
    private final AttestationRepository attestations;
    private final IntegrityFlagRepository flags;
    private final ProjectDirectory projects;
    private final PeopleDirectory people;
    private final OrganisationDirectory organisations;
    private final IdempotencyStore idempotency;
    private final ContributionAccess access;
    private final EligibilityCache eligibility;
    private final SummaryCache summaries;
    private final ContributionConfig config;
    private final Outbox outbox;
    private final Clock clock;

    @Inject
    public AttestationService(ContributionRepository contributions, AttestationRepository attestations,
                              IntegrityFlagRepository flags, ProjectDirectory projects, PeopleDirectory people,
                              OrganisationDirectory organisations, IdempotencyStore idempotency,
                              ContributionAccess access, EligibilityCache eligibility, SummaryCache summaries,
                              ContributionConfig config,
                              @PlatformModule("contribution") Outbox outbox, Clock clock) {
        this.contributions = contributions;
        this.attestations = attestations;
        this.flags = flags;
        this.projects = projects;
        this.people = people;
        this.organisations = organisations;
        this.idempotency = idempotency;
        this.access = access;
        this.eligibility = eligibility;
        this.summaries = summaries;
        this.config = config;
        this.outbox = outbox;
        this.clock = clock;
    }

    /**
     * x-protection project-role OWNER or MAINTAINER, step-up (the step-up is checked on the endpoint). Checks run
     * in this order: not visible (CONTRIBUTION_NOT_FOUND), the request (VALIDATION_FAILED), the verifier
     * (SELF_ATTESTATION, FORBIDDEN, VERIFIER_NOT_ELIGIBLE, VERIFIER_QUOTA_REACHED), the state
     * (INVALID_CONTRIBUTION_STATE), then for ATTEST the level cap (VERIFIER_NOT_ELIGIBLE) and the quality rule
     * (EVIDENCE_REQUIRED, OUTCOME_EVIDENCE_REQUIRED).
     */
    @Transactional
    public Attestation decide(UUID contributionId, Caller caller, UUID idempotencyKey, AttestationDecision decision,
                              List<UUID> confirmedSkillIds, Integer level, String comment) {
        UUID verifier = caller.personId();
        Optional<UUID> earlier = idempotency.find(idempotencyKey, ATTEST_OPERATION, caller.subject());
        if (earlier.isPresent()) {
            return attestations.findById(earlier.get()).orElseThrow();
        }
        Contribution c = access.visible(contributionId, caller);
        ContributionVersion version = contributions.findVersion(c.id(), c.currentVersion()).orElseThrow();
        List<UUID> confirmed = AttestationRules.confirmedSkills(decision, confirmedSkillIds, level, comment, version);

        OffsetDateTime now = OffsetDateTime.now(clock);
        Optional<ProjectSnapshot> project = projects.project(c.projectId());
        UUID organisationId = project.map(ProjectSnapshot::organisationId).orElse(null);
        VerifierFacts facts = facts(c, version, verifier, organisationId, now);
        VerifierBasis basis = AttestationRules.eligibility(facts, decision);
        c.requireAwaitingDecision();

        int activeMembers = projects.activeMembers(c.projectId());
        Reciprocity reciprocity = attestations.reciprocity(verifier, c.contributorId(),
                now.minus(config.integrity().reciprocity().window()));
        Integer granted = null;
        boolean reciprocal = false;
        switch (decision) {
            case ATTEST -> {
                granted = level == null ? 2 : level;
                String cap = AttestationRules.levelCap(activeMembers, facts.projectOrganisationVetted(),
                        capSanction(c, organisationId, now));
                if (cap != null) {
                    throw Errors.forbidden(ContributionErrors.VERIFIER_NOT_ELIGIBLE,
                            cap + ": its contributions stay at level 1");
                }
                List<Evidence> evidence = contributions.evidence(c.id());
                AttestationRules.quality(granted, version, evidence, config.attestation().minScopeLength());
                reciprocal = reciprocity.byContributor() > 0
                        && reciprocity.total() + 1 > config.integrity().reciprocity().limit();
                c.attest(granted, now);
            }
            case REJECT -> c.reject();
            case REQUEST_CHANGES -> c.requestChanges();
        }

        Attestation a = new Attestation(Ids.newId(), c.id(), version.number(), verifier, decision, confirmed, granted,
                comment, basis, AttestationRules.snapshot(facts, basis, activeMembers, reciprocity.total()),
                !reciprocal, now);
        attestations.add(a);
        contributions.save(c);

        if (decision == AttestationDecision.ATTEST) {
            summaries.evictAfterCommit(c.contributorId());
            if (reciprocal) {
                raise(c, a, IntegrityFlagKind.RECIPROCITY, Map.of("attestations", reciprocity.total() + 1,
                        "windowDays", config.integrity().reciprocity().window().toDays()), now);
            }
            if (AttestationRules.reachesQuota(facts)) {
                raise(c, a, IntegrityFlagKind.VERIFIER_QUOTA, Map.of("attestations", facts.attestedThisQuarter() + 1,
                        "quota", facts.quota()), now);
            }
            outbox.publish(ContributionEvents.ATTESTED, c.id(), new ContributionEvents.ContributionAttested(c.id(),
                    c.contributorId(), c.projectId(), c.milestoneId(), verifier, c.type(), granted, confirmed,
                    version.outcome() != null && !version.outcome().isBlank(), !reciprocal, now));
        } else if (decision == AttestationDecision.REJECT) {
            outbox.publish(ContributionEvents.REJECTED, c.id(), new ContributionEvents.ContributionRejected(c.id(),
                    c.contributorId(), c.projectId(), verifier, shorten(comment)));
        }
        idempotency.remember(idempotencyKey, ATTEST_OPERATION, caller.subject(), a.id());
        return a;
    }

    /**
     * For the attestation queue: whether the person may decide on the record at all (eligibility for
     * REQUEST_CHANGES, which leaves out the quota and sponsor independence, as a rejection is still possible).
     * Cached per verifier, record and version; deciding checks everything again.
     */
    public boolean mayDecide(Contribution c, ContributionVersion version, UUID verifier) {
        return eligibility.eligible(verifier, c.id(), version.number(), () -> {
            try {
                UUID organisationId = projects.project(c.projectId()).map(ProjectSnapshot::organisationId)
                        .orElse(null);
                AttestationRules.eligibility(facts(c, version, verifier, organisationId,
                        OffsetDateTime.now(clock)), AttestationDecision.REQUEST_CHANGES);
                return true;
            } catch (PlatformException notEligible) {
                return false;
            }
        });
    }

    private VerifierFacts facts(Contribution c, ContributionVersion version, UUID verifier, UUID organisationId,
                                OffsetDateTime now) {
        Set<UUID> verifierOrganisations = people.activeOrganisations(verifier);
        Set<UUID> shared = new HashSet<>(verifierOrganisations);
        shared.retainAll(people.activeOrganisations(c.contributorId()));
        if (organisationId != null) {
            shared.remove(organisationId);
        }
        Set<UUID> funders = organisations.funders(c.projectId());
        Set<UUID> verifierFunders = new HashSet<>(funders);
        verifierFunders.retainAll(verifierOrganisations);
        OffsetDateTime quarter = quarterStart(now);
        return new VerifierFacts(verifier, c.contributorId(), projects.membership(c.projectId(), verifier).orElse(null),
                new LinkedHashMap<>(people.skillLevels(verifier, version.skillIds())),
                organisationId != null && organisations.vetted(organisationId),
                config.attestation().vettedOwnerException(), shared,
                people.sanctioned(verifier, VERIFIER_SANCTIONS, now),
                attestations.attestedSince(verifier, quarter), config.attestation().quota(),
                Duration.between(now, quarter.plusMonths(3)).toSeconds(), funders, verifierFunders);
    }

    private boolean capSanction(Contribution c, UUID organisationId, OffsetDateTime now) {
        return people.sanctioned(c.contributorId(), CAP_SANCTIONS, now)
                || people.sanctioned(c.projectId(), CAP_SANCTIONS, now)
                || organisationId != null && people.sanctioned(organisationId, CAP_SANCTIONS, now);
    }

    private void raise(Contribution c, Attestation a, IntegrityFlagKind kind, Map<String, Object> detail,
                       OffsetDateTime now) {
        IntegrityFlag flag = IntegrityFlag.raise(Ids.newId(), c.id(), kind, detail, a.id(), now);
        flags.add(flag);
        outbox.publish(ContributionEvents.INTEGRITY_FLAG_RAISED, c.id(), new ContributionEvents.IntegrityFlagRaised(
                flag.id(), c.id(), c.contributorId(), kind, a.verifierId()));
    }

    /** The first day of the calendar quarter, in UTC. */
    static OffsetDateTime quarterStart(OffsetDateTime now) {
        OffsetDateTime utc = now.withOffsetSameInstant(ZoneOffset.UTC);
        int firstMonth = (utc.getMonthValue() - 1) / 3 * 3 + 1;
        return OffsetDateTime.of(utc.getYear(), firstMonth, 1, 0, 0, 0, 0, ZoneOffset.UTC);
    }

    private static String shorten(String comment) {
        String s = comment.strip();
        return s.length() <= REASON_LENGTH ? s : s.substring(0, REASON_LENGTH - 1) + "…";
    }
}
