package org.ngplatform.contribution.application.port;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Read models about people, filled from profile-service, skill-service and trust-safety-service events
 * (LLD 23.3). Every write is idempotent, so a redelivered or late event does no harm.
 */
public interface PeopleDirectory {

    /** The latest consent of the type; not granted when nothing was received (all consents default to off). */
    boolean consented(UUID personId, String type);

    /** ConsentChanged: kept only when newer than what is stored. */
    void saveConsent(UUID personId, String type, boolean granted, OffsetDateTime changedAt);

    /** MembershipChanged: role and status (INVITED, ACTIVE, REMOVED) in an organisation. */
    void saveOrganisationMembership(UUID organisationId, UUID personId, String role, String status);

    /** SkillLevelChanged: the person's current level in the skill. */
    void saveSkillLevel(UUID personId, UUID skillId, String level);

    /** SanctionApplied and SanctionLifted, by sanction ID. */
    void saveSanction(UUID sanctionId, String subjectType, UUID subjectId, String type, boolean active,
                      OffsetDateTime until);

    /** The person's current level in each of the skills that has one (SkillLevelChanged). */
    Map<UUID, String> skillLevels(UUID personId, Collection<UUID> skillIds);

    /** Organisations in which the person is an ACTIVE member. */
    Set<UUID> activeOrganisations(UUID personId);

    /** True when a sanction of one of the types is active on the subject (a person, a project or an organisation). */
    boolean sanctioned(UUID subjectId, Set<String> types, OffsetDateTime now);

    /** PersonErased: everything stored about the person in these read models is removed. */
    void forget(UUID personId);
}
