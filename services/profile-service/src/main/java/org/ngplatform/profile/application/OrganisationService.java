package org.ngplatform.profile.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.platform.rest.ETags;
import org.ngplatform.profile.application.Views.MembershipSummaryView;
import org.ngplatform.profile.application.Views.OrganisationView;
import org.ngplatform.profile.application.events.ProfileEvents;
import org.ngplatform.profile.application.port.AccessLevelRepository;
import org.ngplatform.profile.application.port.Caller;
import org.ngplatform.profile.application.port.Cursors;
import org.ngplatform.profile.application.port.IdempotencyStore;
import org.ngplatform.profile.application.port.MembershipRepository;
import org.ngplatform.profile.application.port.OrganisationRepository;
import org.ngplatform.profile.application.port.Page;
import org.ngplatform.profile.domain.AccessLevelGrant;
import org.ngplatform.profile.domain.MemberRole;
import org.ngplatform.profile.domain.Membership;
import org.ngplatform.profile.domain.Organisation;
import org.ngplatform.profile.domain.OrganisationDraft;
import org.ngplatform.profile.domain.Person;

import java.net.URI;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Registering, reading and updating organisations (LLD 23.1). */
@ApplicationScoped
public class OrganisationService {

    static final String CREATE_OPERATION = "createOrganisation";

    private final OrganisationRepository organisations;
    private final MembershipRepository memberships;
    private final AccessLevelRepository accessLevels;
    private final IdempotencyStore idempotency;
    private final ProfileAccess access;
    private final OrganisationQueries queries;
    private final Outbox outbox;
    private final Clock clock;

    @Inject
    public OrganisationService(OrganisationRepository organisations, MembershipRepository memberships,
                               AccessLevelRepository accessLevels, IdempotencyStore idempotency,
                               ProfileAccess access, OrganisationQueries queries,
                               @PlatformModule("profile") Outbox outbox, Clock clock) {
        this.organisations = organisations;
        this.memberships = memberships;
        this.accessLevels = accessLevels;
        this.idempotency = idempotency;
        this.access = access;
        this.queries = queries;
        this.outbox = outbox;
        this.clock = clock;
    }

    /** Registers the organisation, makes the caller its owner and opens vetting (OrganisationRegistered). */
    @Transactional
    public OrganisationView create(Caller caller, UUID idempotencyKey, OrganisationDraft draft) {
        Person person = access.activePerson(caller);
        Optional<UUID> earlier = idempotency.find(idempotencyKey, CREATE_OPERATION, caller.subject());
        if (earlier.isPresent()) {
            return view(access.organisation(earlier.get()), true);
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        Organisation organisation = Organisation.register(Ids.newId(), draft, now);
        organisations.save(organisation);
        Membership owner = Membership.founder(Ids.newId(), organisation.id(), person.id(), now);
        memberships.save(owner);
        idempotency.remember(idempotencyKey, CREATE_OPERATION, caller.subject(), organisation.id());

        outbox.publish("OrganisationRegistered", organisation.id(), new ProfileEvents.OrganisationRegistered(
                organisation.id(), organisation.name(), organisation.type(), organisation.country(),
                organisation.website() == null ? null : URI.create(organisation.website()), person.id()));
        outbox.publish("MembershipChanged", organisation.id(), new ProfileEvents.MembershipChanged(
                organisation.id(), person.id(), MemberRole.OWNER, owner.status()));
        return view(organisation, true);
    }

    /** Members and staff see the full record; everyone else the public summary. */
    @Transactional
    public OrganisationView get(UUID organisationId, Caller caller) {
        boolean full = ProfileAccess.isStaff(caller)
                || access.personIfAny(caller).map(p -> access.isActiveMember(organisationId, p)).orElse(false);
        if (!full) {
            Views.OrganisationSummary s = queries.summary(organisationId);
            Organisation summary = new Organisation(s.id(), s.name(), s.type(), null, s.country(), s.website(),
                    s.description(), s.status(), null, 0, null);
            return new OrganisationView(summary, null, false);
        }
        return view(access.organisation(organisationId), true);
    }

    @Transactional
    public OrganisationView update(UUID organisationId, Caller caller, String ifMatch, OrganisationDraft changes) {
        Person person = access.activePerson(caller);
        Organisation organisation = access.organisation(organisationId);
        access.requireRole(organisationId, person, MemberRole.OWNER);
        ETags.requireMatch(ifMatch, organisation.version());
        organisation.update(changes);
        organisations.save(organisation);
        queries.evict(organisationId);
        outbox.publish("OrganisationChanged", organisationId, new ProfileEvents.OrganisationChanged(
                organisationId, organisation.name(), organisation.type(), organisation.status()));
        return view(organisation, true);
    }

    @Transactional
    public Page<MembershipSummaryView> listMine(Caller caller, String cursor, Integer limit) {
        Person person = access.activePerson(caller);
        int max = Cursors.limit(limit);
        return Cursors.page(memberships.listOpenByPerson(person.id(), Cursors.decode(cursor), max + 1), max,
                        Membership::id)
                .map(m -> new MembershipSummaryView(m.id(), m.organisationId(),
                        access.organisation(m.organisationId()).name(), m.role(), m.status()));
    }

    private OrganisationView view(Organisation organisation, boolean full) {
        return new OrganisationView(organisation,
                AccessLevelGrant.current(accessLevels.all(organisation.id()), OffsetDateTime.now(clock)), full);
    }
}
