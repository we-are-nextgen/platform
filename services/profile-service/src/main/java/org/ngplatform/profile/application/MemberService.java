package org.ngplatform.profile.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.profile.application.events.ProfileEvents;
import org.ngplatform.profile.application.port.Caller;
import org.ngplatform.profile.application.port.Cursors;
import org.ngplatform.profile.application.port.MembershipRepository;
import org.ngplatform.profile.application.port.Page;
import org.ngplatform.profile.application.port.PersonRepository;
import org.ngplatform.profile.domain.MemberRole;
import org.ngplatform.profile.domain.Membership;
import org.ngplatform.profile.domain.Person;
import org.ngplatform.profile.domain.ProfileErrors;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Organisation members: invite, accept or decline, list and remove (LLD 23.1). */
@ApplicationScoped
public class MemberService {

    private final MembershipRepository memberships;
    private final PersonRepository people;
    private final ProfileAccess access;
    private final Outbox outbox;
    private final Clock clock;

    @Inject
    public MemberService(MembershipRepository memberships, PersonRepository people, ProfileAccess access,
                         @PlatformModule("profile") Outbox outbox, Clock clock) {
        this.memberships = memberships;
        this.people = people;
        this.access = access;
        this.outbox = outbox;
        this.clock = clock;
    }

    @Transactional
    public Page<Membership> list(UUID organisationId, Caller caller, String cursor, Integer limit) {
        access.organisation(organisationId);
        if (!ProfileAccess.isStaff(caller)) {
            access.requireRole(organisationId, access.activePerson(caller));
        }
        int max = Cursors.limit(limit);
        return Cursors.page(memberships.listOpenByOrganisation(organisationId, Cursors.decode(cursor), max + 1),
                max, Membership::id);
    }

    @Transactional
    public Membership invite(UUID organisationId, Caller caller, UUID personId, String email, MemberRole role) {
        access.organisation(organisationId);
        Person owner = access.activePerson(caller);
        access.requireRole(organisationId, owner, MemberRole.OWNER);
        if (personId != null) {
            people.findById(personId).filter(p -> p.status() == org.ngplatform.profile.domain.PersonStatus.ACTIVE)
                    .orElseThrow(() -> Errors.notFound(ProfileErrors.PROFILE_NOT_FOUND, "No person " + personId));
            if (memberships.findOpen(organisationId, personId).isPresent()) {
                throw Errors.conflict(ProfileErrors.MEMBERSHIP_EXISTS, "Already a member or invited");
            }
        } else if (email != null && memberships.findOpenByEmail(organisationId, email).isPresent()) {
            throw Errors.conflict(ProfileErrors.MEMBERSHIP_EXISTS, "Already invited");
        }
        Membership invitation = Membership.invite(Ids.newId(), organisationId, personId, email, role, owner.id(),
                OffsetDateTime.now(clock));
        memberships.save(invitation);
        publish(invitation);
        return invitation;
    }

    @Transactional
    public void remove(UUID organisationId, Caller caller, UUID personId) {
        access.organisation(organisationId);
        access.requireRole(organisationId, access.activePerson(caller), MemberRole.OWNER);
        Membership membership = memberships.findOpen(organisationId, personId)
                .orElseThrow(() -> Errors.notFound(ProfileErrors.MEMBERSHIP_NOT_FOUND, "Not a member"));
        if (membership.isActiveOwner() && memberships.countActiveOwners(organisationId) <= 1) {
            throw Errors.conflict(ProfileErrors.LAST_OWNER, "The last owner cannot be removed");
        }
        membership.remove();
        memberships.save(membership);
        publish(membership);
    }

    @Transactional
    public Membership accept(Caller caller, UUID membershipId) {
        Person person = access.activePerson(caller);
        Membership invitation = invitationFor(person, caller, membershipId);
        if (memberships.findOpen(invitation.organisationId(), person.id())
                .filter(m -> !m.id().equals(invitation.id())).isPresent()) {
            throw Errors.conflict(ProfileErrors.MEMBERSHIP_EXISTS, "Already a member");
        }
        invitation.accept(person.id());
        memberships.save(invitation);
        publish(invitation);
        return invitation;
    }

    @Transactional
    public void decline(Caller caller, UUID membershipId) {
        Person person = access.activePerson(caller);
        Membership invitation = invitationFor(person, caller, membershipId);
        invitation.decline();
        memberships.save(invitation);
        publish(invitation);
    }

    private Membership invitationFor(Person person, Caller caller, UUID membershipId) {
        return memberships.findById(membershipId)
                .filter(m -> m.isAddressedTo(person.id(), caller.email()))
                .orElseThrow(() -> Errors.notFound(ProfileErrors.INVITATION_NOT_FOUND, "No open invitation"));
    }

    /** MembershipChanged needs a person; email invitations are announced once accepted. */
    private void publish(Membership m) {
        if (m.personId() != null) {
            outbox.publish("MembershipChanged", m.organisationId(), new ProfileEvents.MembershipChanged(
                    m.organisationId(), m.personId(), m.role(), m.status()));
        }
    }
}
