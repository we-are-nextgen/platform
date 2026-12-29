package org.ngplatform.skill.application.port;

import java.time.OffsetDateTime;
import java.util.UUID;

/** PUBLIC_PROFILE consent from profile-service's ConsentChanged. */
public interface Consents {

    boolean publicProfile(UUID personId);

    /** Stores the consent unless a later change is already stored. */
    void save(UUID personId, boolean granted, OffsetDateTime changedAt);

    void forget(UUID personId);

    /** Erasure: the person's proposals keep a pseudonym as their author and lose their note. */
    void anonymiseProposals(UUID personId, UUID pseudonym);
}
