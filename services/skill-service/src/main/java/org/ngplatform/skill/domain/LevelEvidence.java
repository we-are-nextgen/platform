package org.ngplatform.skill.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * One attested contribution that confirmed a skill. counts is false while a reciprocity flag holds the attestation
 * back (ContributionAttested.countsForSkills), until IntegrityFlagCleared.
 */
public record LevelEvidence(UUID contributionId, UUID verifierId, int level, String contributionType, boolean counts,
                            OffsetDateTime attestedAt) {
}
