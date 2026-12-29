package org.ngplatform.skill.domain;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A skill of the taxonomy with its aliases; version is the ETag. */
public record Skill(UUID id, String code, UUID areaId, SkillType type, Map<String, String> names, SkillStatus status,
                    int taxonomyVersion, String escoUri, String sfiaCode, List<String> aliases, long version) {

    public Skill {
        names = Map.copyOf(names);
        aliases = List.copyOf(aliases);
    }

    public boolean retired() {
        return status == SkillStatus.RETIRED;
    }
}
