package org.ngplatform.skill.domain;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A job role as a bundle of skills; trackId is optional in wave 1 (decided on #39). */
public record JobRole(UUID id, String code, UUID trackId, Map<String, String> names, List<UUID> skillIds,
                      long version) {

    public JobRole {
        names = Map.copyOf(names);
        skillIds = List.copyOf(skillIds);
    }
}
