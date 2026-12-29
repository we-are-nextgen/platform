package org.ngplatform.skill.domain;

import java.time.OffsetDateTime;
import java.time.Period;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The level calculation of LLD 23.4, with its thresholds as configuration (D40):
 * <ul>
 *   <li>Demonstrated: at least {@code demonstratedMin} attested contributions (level 2 or higher) with the skill</li>
 *   <li>Established: at least {@code establishedMin} of them from at least {@code establishedVerifiers} distinct
 *       verifiers, or at least {@code establishedLevel3} at level 3</li>
 *   <li>Recognised: Established, evidence spread over at least {@code recognisedSpan}, and at least
 *       {@code recognisedMentoring} REVIEW or TEACHING_MENTORING contributions</li>
 *   <li>Dated: no new evidence for {@code datedAfter}; the level stays</li>
 * </ul>
 * Only evidence that counts is used. With no counting evidence the person keeps DECLARED if they declared the skill,
 * and has no level otherwise.
 */
public record LevelRules(int demonstratedMin, int establishedMin, int establishedVerifiers, int establishedLevel3,
                         Period recognisedSpan, int recognisedMentoring, Period datedAfter) {

    static final Set<String> MENTORING_TYPES = Set.of("REVIEW", "TEACHING_MENTORING");

    /** The person's level in the skill, or empty when they neither declared it nor have counting evidence. */
    public Optional<PersonSkill> compute(UUID personId, UUID skillId, boolean declared, List<LevelEvidence> evidence,
                                         OffsetDateTime now) {
        List<LevelEvidence> counting = evidence.stream().filter(LevelEvidence::counts).toList();
        if (counting.isEmpty() && !declared) {
            return Optional.empty();
        }
        int verified = counting.size();
        int verifiers = (int) counting.stream().map(LevelEvidence::verifierId).filter(Objects::nonNull)
                .collect(Collectors.toSet()).size();
        int level3 = (int) counting.stream().filter(e -> e.level() >= 3).count();
        int mentoring = (int) counting.stream().filter(e -> MENTORING_TYPES.contains(e.contributionType())).count();
        OffsetDateTime first = counting.stream().map(LevelEvidence::attestedAt).min(Comparator.naturalOrder())
                .orElse(null);
        OffsetDateTime last = counting.stream().map(LevelEvidence::attestedAt).max(Comparator.naturalOrder())
                .orElse(null);

        SkillLevel level = SkillLevel.DECLARED;
        if (verified >= demonstratedMin) {
            level = SkillLevel.DEMONSTRATED;
        }
        boolean established = (verified >= establishedMin && verifiers >= establishedVerifiers)
                || level3 >= establishedLevel3;
        if (verified >= demonstratedMin && established) {
            level = SkillLevel.ESTABLISHED;
            if (first != null && !first.plus(recognisedSpan).isAfter(last) && mentoring >= recognisedMentoring) {
                level = SkillLevel.RECOGNISED;
            }
        }
        return Optional.of(new PersonSkill(personId, skillId, level, declared, verified, verifiers, level3, mentoring,
                first, last, dated(last, now)));
    }

    /** True when the last evidence is older than datedAfter. */
    public boolean dated(OffsetDateTime lastEvidenceAt, OffsetDateTime now) {
        return lastEvidenceAt != null && lastEvidenceAt.plus(datedAfter).isBefore(now);
    }
}
