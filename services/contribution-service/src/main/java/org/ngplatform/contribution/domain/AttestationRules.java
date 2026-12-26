package org.ngplatform.contribution.domain;

import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.FieldError;
import org.ngplatform.platform.errors.SharedErrorCodes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The verifier-eligibility and integrity rules of LLD 23.3, as pure functions of facts the application layer reads
 * from the read models. Every check answers with the contract's error code; {@link #snapshot} records the facts
 * an attestation was allowed on.
 */
public final class AttestationRules {

    /** Skill levels that make a verifier eligible on SKILL_LEVEL: Demonstrated or higher. */
    public static final Set<String> VERIFYING_LEVELS = Set.of("DEMONSTRATED", "ESTABLISHED", "RECOGNISED");

    private AttestationRules() {
    }

    /**
     * What is known about the verifier and the contribution when the decision is made.
     *
     * @param membership              the verifier's membership of the project, or null
     * @param skillLevels             the verifier's levels in the version's claimed skills
     * @param projectOrganisationVetted the project's organisation is VETTED
     * @param vettedOwnerException    contribution.attestation.vetted-owner-exception
     * @param sharedOrganisations     organisations other than the project's in which verifier and contributor are
     *                                both active members
     * @param verifierSanctioned      the verifier has an active sanction other than a warning
     * @param attestedThisQuarter     ATTEST decisions by the verifier in the current calendar quarter
     * @param quota                   the most ATTEST decisions per verifier and quarter
     * @param quotaResetsInSeconds    until the next quarter starts (Retry-After)
     * @param projectFunders          organisations with an active funding commitment for the project
     * @param verifierFunderOrganisations the funders in which the verifier is an active member
     */
    public record VerifierFacts(UUID verifierId, UUID contributorId, ProjectMembership membership,
                                Map<UUID, String> skillLevels, boolean projectOrganisationVetted,
                                boolean vettedOwnerException, Set<UUID> sharedOrganisations,
                                boolean verifierSanctioned, int attestedThisQuarter, int quota,
                                long quotaResetsInSeconds, Set<UUID> projectFunders,
                                Set<UUID> verifierFunderOrganisations) {

        boolean holdsLevel() {
            return skillLevels.values().stream().anyMatch(VERIFYING_LEVELS::contains);
        }

        boolean isOwner() {
            return membership != null && membership.active() && membership.role() == ProjectRole.OWNER;
        }
    }

    /**
     * Who may decide, in order: not the contributor (SELF_ATTESTATION); an active owner or maintainer (FORBIDDEN);
     * not sanctioned, sharing no organisation with the contributor outside the project, and holding Demonstrated
     * in a claimed skill or, with the launch exception, owning a project of a VETTED organisation
     * (VERIFIER_NOT_ELIGIBLE). For ATTEST also: under the quarterly quota (VERIFIER_QUOTA_REACHED), and sponsor
     * independence, checked per project (VERIFIER_NOT_ELIGIBLE).
     */
    public static VerifierBasis eligibility(VerifierFacts f, AttestationDecision decision) {
        if (f.verifierId().equals(f.contributorId())) {
            throw Errors.forbidden(ContributionErrors.SELF_ATTESTATION, "You cannot decide on your own contribution");
        }
        if (f.membership() == null || !f.membership().verifies()) {
            throw Errors.forbidden(SharedErrorCodes.FORBIDDEN, "Only the project's owner and maintainers decide");
        }
        if (f.verifierSanctioned()) {
            throw notEligible("You have an active sanction");
        }
        if (!f.sharedOrganisations().isEmpty()) {
            throw notEligible("You and the contributor belong to the same organisation outside this project");
        }
        VerifierBasis basis;
        if (f.holdsLevel()) {
            basis = VerifierBasis.SKILL_LEVEL;
        } else if (f.vettedOwnerException() && f.isOwner() && f.projectOrganisationVetted()) {
            basis = VerifierBasis.VETTED_PROJECT_OWNER;
        } else {
            throw notEligible("You need Demonstrated or higher in one of the claimed skills");
        }
        if (decision == AttestationDecision.ATTEST) {
            if (f.attestedThisQuarter() >= f.quota()) {
                throw Errors.rateLimited(ContributionErrors.VERIFIER_QUOTA_REACHED,
                        (int) Math.max(1, Math.min(Integer.MAX_VALUE, f.quotaResetsInSeconds())),
                        "At most " + f.quota() + " attestations per quarter");
            }
            if (f.projectFunders().size() == 1 && !f.verifierFunderOrganisations().isEmpty()) {
                throw notEligible("The project is funded by your organisation alone: another verifier of the "
                        + "project, not from that organisation, has to attest");
            }
        }
        return basis;
    }

    /** True when the verifier's next ATTEST reaches the quota: a VERIFIER_QUOTA flag is raised for review. */
    public static boolean reachesQuota(VerifierFacts f) {
        return f.attestedThisQuarter() + 1 >= f.quota();
    }

    /**
     * Project vetting and sanctions (LLD 23.3): contributions to a project with fewer than two active members, of
     * an organisation that is not VETTED (or of none), or under a LEVEL_CAP sanction on the contributor, the
     * project or its organisation, stay at level 1 at most. Returns the reason, or null when level 2 is possible.
     */
    public static String levelCap(int activeMembers, boolean organisationVetted, boolean levelCapSanction) {
        if (activeMembers < 2) {
            return "The project has a single member";
        }
        if (!organisationVetted) {
            return "The project's organisation is not vetted";
        }
        if (levelCapSanction) {
            return "A level cap applies";
        }
        return null;
    }

    /**
     * Quality (LLD 23.3): level 2 needs at least one evidence item and a scope of at least minScope characters
     * (EVIDENCE_REQUIRED); level 3 also an outcome and an outcome evidence item, a LINK or a FILE
     * (OUTCOME_EVIDENCE_REQUIRED).
     */
    public static void quality(int level, ContributionVersion version, List<Evidence> evidence, int minScope) {
        String scope = version.scope() == null ? "" : version.scope().strip();
        if (evidence.isEmpty() || scope.length() < minScope) {
            throw Errors.unprocessable(ContributionErrors.EVIDENCE_REQUIRED,
                    "Level 2 needs at least one evidence item and a scope of at least " + minScope + " characters");
        }
        if (level == 3) {
            boolean outcome = version.outcome() != null && !version.outcome().isBlank();
            boolean outcomeEvidence = evidence.stream()
                    .anyMatch(e -> e.kind() == EvidenceKind.LINK || e.kind() == EvidenceKind.FILE);
            if (!outcome || !outcomeEvidence) {
                throw Errors.unprocessable(ContributionErrors.OUTCOME_EVIDENCE_REQUIRED,
                        "Level 3 needs an outcome and an outcome evidence item (a link or a file)");
            }
        }
    }

    /**
     * The request itself: ATTEST grants level 2 or 3 (2 when left out) and confirms some of the version's claimed
     * skills (all of them when the list is left out or empty, as the generated model cannot tell the two apart;
     * removed tags do not count); REJECT and REQUEST_CHANGES need a
     * comment for the contributor. Returns the confirmed skills.
     */
    public static List<UUID> confirmedSkills(AttestationDecision decision, List<UUID> confirmed, Integer level,
                                             String comment, ContributionVersion version) {
        List<FieldError> errors = new ArrayList<>();
        List<UUID> skills = List.of();
        if (decision == AttestationDecision.ATTEST) {
            skills = confirmed == null || confirmed.isEmpty() ? version.skillIds()
                    : confirmed.stream().distinct().toList();
            if (!version.skillIds().containsAll(skills)) {
                errors.add(new FieldError("confirmedSkillIds", "INVALID", "Only claimed skills can be confirmed"));
            }
            if (level != null && (level < 2 || level > 3)) {
                errors.add(new FieldError("level", "INVALID", "An attestation grants level 2 or 3"));
            }
        } else {
            if (comment == null || comment.isBlank()) {
                errors.add(new FieldError("comment", "REQUIRED", "Tell the contributor why"));
            }
            if ((confirmed != null && !confirmed.isEmpty()) || level != null) {
                errors.add(new FieldError("decision", "INVALID", "Only ATTEST confirms skills and grants a level"));
            }
        }
        if (!errors.isEmpty()) {
            throw Errors.validation(errors);
        }
        return skills;
    }

    /** The facts an attestation was allowed on, without person IDs (erasure leaves the snapshot as it is). */
    public static Map<String, Object> snapshot(VerifierFacts f, VerifierBasis basis, int activeMembers,
                                               int reciprocal) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("basis", basis.name());
        s.put("projectRole", f.membership().role().name());
        Map<String, String> levels = new LinkedHashMap<>();
        f.skillLevels().forEach((skill, level) -> levels.put(skill.toString(), level));
        s.put("skillLevels", levels);
        s.put("projectOrganisationVetted", f.projectOrganisationVetted());
        s.put("vettedOwnerException", f.vettedOwnerException());
        s.put("sharedOrganisations", f.sharedOrganisations().size());
        s.put("attestedThisQuarter", f.attestedThisQuarter());
        s.put("quota", f.quota());
        s.put("projectFunders", f.projectFunders().size());
        s.put("verifierFromFunder", !f.verifierFunderOrganisations().isEmpty());
        s.put("activeProjectMembers", activeMembers);
        s.put("reciprocalAttestations", reciprocal);
        return s;
    }

    private static RuntimeException notEligible(String detail) {
        return Errors.forbidden(ContributionErrors.VERIFIER_NOT_ELIGIBLE, detail);
    }
}
