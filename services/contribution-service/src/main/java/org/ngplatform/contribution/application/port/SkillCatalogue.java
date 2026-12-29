package org.ngplatform.contribution.application.port;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/** The taxonomy's skills as skill-service publishes them (#46): a contribution names only active skills. */
public interface SkillCatalogue {

    /** The skills of the list that are unknown or retired. */
    Set<UUID> unavailable(Collection<UUID> skillIds);

    /** SkillPublished; ignored when an event of a newer taxonomy version was already applied. */
    void published(UUID skillId, int taxonomyVersion);

    /** SkillRetired; ignored when an event of a newer taxonomy version was already applied. */
    void retired(UUID skillId, int taxonomyVersion);
}
