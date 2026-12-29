package org.ngplatform.skill.domain;

import java.util.Map;
import java.util.UUID;

/** A skill area; trackId is optional in wave 1 (decided on #39). */
public record SkillArea(UUID id, UUID trackId, String code, Map<String, String> names, long version) {

    public SkillArea {
        names = Map.copyOf(names);
    }
}
