package org.ngplatform.skill.application;

import org.ngplatform.skill.domain.SkillLevel;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Read views returned by the use cases; PersonSkills is the value of the skill.person-skills cache. */
public final class Views {

    private Views() {
    }

    public record PersonSkillView(UUID skillId, String code, Map<String, String> names, SkillLevel level,
                                  boolean declared, int verifiedCount, int distinctVerifiers, boolean dated,
                                  OffsetDateTime lastEvidenceAt) {
    }

    public record PersonSkills(UUID personId, List<PersonSkillView> skills) {

        public PersonSkills {
            skills = List.copyOf(skills);
        }

        /** Demonstrated and above: what a public profile shows (LLD 23.4). */
        public PersonSkills publicOnly() {
            return new PersonSkills(personId,
                    skills.stream().filter(s -> s.level().atLeast(SkillLevel.DEMONSTRATED)).toList());
        }
    }

    public record ResolvedTerm(String term, UUID skillId, String code) {
    }
}
