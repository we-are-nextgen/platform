package org.ngplatform.skill.application.events;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Event names and data of contracts/asyncapi.yaml; absent optional fields are left out. */
public final class SkillEvents {

    public static final String LEVEL_CHANGED = "SkillLevelChanged";
    public static final String PUBLISHED = "SkillPublished";
    public static final String RETIRED = "SkillRetired";
    public static final String TAXONOMY_VERSION_PUBLISHED = "TaxonomyVersionPublished";

    private SkillEvents() {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SkillLevelChanged(UUID personId, UUID skillId, String from, String to, boolean dated,
                                    int verifiedCount, int distinctVerifiers) {
    }

    public record SkillPublished(UUID skillId, String code, UUID areaId, String type, int taxonomyVersion) {
    }

    public record SkillRetired(UUID skillId, String code, int taxonomyVersion) {
    }

    public record TaxonomyVersionPublished(int taxonomyVersion, OffsetDateTime publishedAt,
                                           List<UUID> changedSkillIds) {
    }
}
