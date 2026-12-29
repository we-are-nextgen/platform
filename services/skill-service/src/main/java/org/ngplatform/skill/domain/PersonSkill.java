package org.ngplatform.skill.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

/** A person's level in one skill, recomputed from their evidence (LLD 23.4). */
public record PersonSkill(UUID personId, UUID skillId, SkillLevel level, boolean declared, int verifiedCount,
                          int distinctVerifiers, int level3Count, int mentoringCount, OffsetDateTime firstEvidenceAt,
                          OffsetDateTime lastEvidenceAt, boolean dated) {

    /** What SkillLevelChanged reports: a change in any of these publishes the event. */
    public boolean sameReportedState(PersonSkill other) {
        return other != null && level == other.level && dated == other.dated && verifiedCount == other.verifiedCount
                && distinctVerifiers == other.distinctVerifiers;
    }
}
