package org.ngplatform.profile.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.SharedErrorCodes;
import org.ngplatform.profile.application.port.Caller;
import org.ngplatform.profile.application.port.MembershipRepository;
import org.ngplatform.profile.application.port.OrganisationRepository;
import org.ngplatform.profile.application.port.PersonRepository;
import org.ngplatform.profile.domain.MemberRole;
import org.ngplatform.profile.domain.Membership;
import org.ngplatform.profile.domain.MembershipStatus;
import org.ngplatform.profile.domain.Organisation;
import org.ngplatform.profile.domain.Person;
import org.ngplatform.profile.domain.ProfileErrors;

import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

/**
 * Lookups and organisation-role checks shared by the use cases. profile-service owns memberships, so it
 * checks roles against its own tables rather than the person context the other services use.
 */
@ApplicationScoped
public class ProfileAccess {

    public static final String STAFF_ADMIN = "platform-admin";
    public static final String STAFF_MODERATOR = "moderator";

    private final PersonRepository people;
    private final OrganisationRepository organisations;
    private final MembershipRepository memberships;

    @Inject
    public ProfileAccess(PersonRepository people, OrganisationRepository organisations,
                         MembershipRepository memberships) {
        this.people = people;
        this.organisations = organisations;
        this.memberships = memberships;
    }

    /** The caller's active profile; PROFILE_NOT_FOUND when there is none yet (call GET /me first). */
    public Person activePerson(Caller caller) {
        Person person = people.findBySubject(caller.subject())
                .orElseThrow(() -> Errors.notFound(ProfileErrors.PROFILE_NOT_FOUND, "No profile for this account"));
        person.requireActive();
        return person;
    }

    public Optional<Person> personIfAny(Caller caller) {
        return caller == null ? Optional.empty() : people.findBySubject(caller.subject());
    }

    public Organisation organisation(UUID organisationId) {
        return organisations.findById(organisationId)
                .orElseThrow(() -> Errors.notFound(ProfileErrors.ORGANISATION_NOT_FOUND, "No organisation " + organisationId));
    }

    /** The caller's active membership with one of the roles; FORBIDDEN otherwise. */
    public Membership requireRole(UUID organisationId, Person person, MemberRole... roles) {
        return memberships.findOpen(organisationId, person.id())
                .filter(m -> m.status() == MembershipStatus.ACTIVE)
                .filter(m -> roles.length == 0 || Arrays.asList(roles).contains(m.role()))
                .orElseThrow(() -> Errors.forbidden(SharedErrorCodes.FORBIDDEN, "Organisation role required"));
    }

    public boolean isActiveMember(UUID organisationId, Person person) {
        return memberships.findOpen(organisationId, person.id())
                .map(m -> m.status() == MembershipStatus.ACTIVE).orElse(false);
    }

    public static boolean isStaff(Caller caller) {
        return caller != null && (caller.hasRole(STAFF_ADMIN) || caller.hasRole(STAFF_MODERATOR));
    }
}
