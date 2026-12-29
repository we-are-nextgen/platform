package org.ngplatform.skill.application.port;

import java.util.UUID;

/**
 * skill.taxonomy and skill.person-skills (LLD 23.4, Redis). Clears run after the transaction commits, so a read in
 * between cannot put the old value back.
 */
public interface SkillCaches {

    String TAXONOMY = "skill.taxonomy";
    String PERSON_SKILLS = "skill.person-skills";

    void evictTaxonomyAfterCommit();

    void evictPersonAfterCommit(UUID personId);
}
