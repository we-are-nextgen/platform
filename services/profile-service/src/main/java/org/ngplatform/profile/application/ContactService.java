package org.ngplatform.profile.application;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.profile.application.events.ProfileEvents;
import org.ngplatform.profile.application.port.BlockRepository;
import org.ngplatform.profile.application.port.Caller;
import org.ngplatform.profile.application.port.ContactRequestRepository;
import org.ngplatform.profile.application.port.ContactRequestRepository.Direction;
import org.ngplatform.profile.application.port.Cursors;
import org.ngplatform.profile.application.port.IdempotencyStore;
import org.ngplatform.profile.application.port.MembershipRepository;
import org.ngplatform.profile.application.port.Page;
import org.ngplatform.profile.application.port.PersonRepository;
import org.ngplatform.profile.domain.Block;
import org.ngplatform.profile.domain.ConsentType;
import org.ngplatform.profile.domain.ContactRequest;
import org.ngplatform.profile.domain.ContactRules;
import org.ngplatform.profile.domain.ContactStatus;
import org.ngplatform.profile.domain.MemberRole;
import org.ngplatform.profile.domain.MembershipStatus;
import org.ngplatform.profile.domain.Organisation;
import org.ngplatform.profile.domain.OrganisationStatus;
import org.ngplatform.profile.domain.Person;
import org.ngplatform.profile.domain.PersonStatus;
import org.ngplatform.profile.domain.ProfileErrors;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Recruiter contact requests and blocks (LLD 23.1, D16). */
@ApplicationScoped
public class ContactService {

    static final String CREATE_OPERATION = "createContactRequest";

    private final ContactRequestRepository requests;
    private final BlockRepository blocks;
    private final PersonRepository people;
    private final MembershipRepository memberships;
    private final IdempotencyStore idempotency;
    private final ProfileAccess access;
    private final Outbox outbox;
    private final Clock clock;
    private final ContactRules rules;

    @Inject
    public ContactService(ContactRequestRepository requests, BlockRepository blocks, PersonRepository people,
                          MembershipRepository memberships, IdempotencyStore idempotency, ProfileAccess access,
                          @PlatformModule("profile") Outbox outbox, Clock clock, ContactConfig config) {
        this.requests = requests;
        this.blocks = blocks;
        this.people = people;
        this.memberships = memberships;
        this.idempotency = idempotency;
        this.access = access;
        this.outbox = outbox;
        this.clock = clock;
        this.rules = new ContactRules(config.cooldown(), config.weeklyLimit(), config.expiry());
    }

    public record ContactRequestView(ContactRequest request, String organisationName) {
    }

    @Transactional
    public ContactRequestView create(Caller caller, UUID idempotencyKey, UUID personId, UUID organisationId,
                                     String message) {
        Person recruiter = access.activePerson(caller);
        Optional<UUID> earlier = idempotency.find(idempotencyKey, CREATE_OPERATION, caller.subject());
        if (earlier.isPresent()) {
            return view(requests.findById(earlier.get()).orElseThrow());
        }
        Organisation organisation = access.organisation(organisationId);
        Person person = people.findById(personId).filter(p -> p.status() == PersonStatus.ACTIVE)
                .orElseThrow(() -> Errors.notFound(ProfileErrors.PROFILE_NOT_FOUND, "No person " + personId));
        OffsetDateTime now = OffsetDateTime.now(clock);
        OffsetDateTime weekAgo = now.minusDays(7);
        boolean isRecruiter = memberships.findOpen(organisationId, recruiter.id())
                .filter(m -> m.status() == MembershipStatus.ACTIVE && m.role() == MemberRole.RECRUITER).isPresent();
        rules.check(new ContactRules.Facts(
                organisation.status() == OrganisationStatus.VETTED,
                isRecruiter,
                person.hasConsent(ConsentType.RECRUITER_VISIBILITY),
                blocks.blocks(person.id(), recruiter.id(), organisationId),
                requests.pendingExists(recruiter.id(), person.id()),
                requests.lastDeclinedAt(recruiter.id(), person.id()).orElse(null),
                requests.countSentSince(recruiter.id(), weekAgo),
                requests.oldestSentSince(recruiter.id(), weekAgo).orElse(null)), now);

        ContactRequest request = ContactRequest.send(Ids.newId(), recruiter.id(), organisationId, person.id(),
                message, now, rules.expiry());
        requests.save(request);
        idempotency.remember(idempotencyKey, CREATE_OPERATION, caller.subject(), request.id());
        outbox.publish("ContactRequested", request.id(), new ProfileEvents.ContactRequested(request.id(),
                organisationId, recruiter.id(), person.id(), request.expiresAt()));
        return view(request, organisation.name());
    }

    @Transactional
    public ContactRequestView get(Caller caller, UUID requestId) {
        Person me = access.activePerson(caller);
        return view(mine(me, requestId));
    }

    @Transactional
    public ContactRequestView accept(Caller caller, UUID requestId, boolean shareEmail, List<String> links) {
        Person me = access.activePerson(caller);
        ContactRequest request = mine(me, requestId);
        request.accept(me.id(), shareEmail ? caller.email() : null, links, OffsetDateTime.now(clock));
        requests.save(request);
        outbox.publish("ContactRequestAccepted", request.id(), new ProfileEvents.ContactRequestAccepted(
                request.id(), request.organisationId(), request.recruiterId(), request.personId()));
        return view(request);
    }

    @Transactional
    public ContactRequestView decline(Caller caller, UUID requestId) {
        Person me = access.activePerson(caller);
        ContactRequest request = mine(me, requestId);
        request.decline(me.id(), OffsetDateTime.now(clock));
        requests.save(request);
        outbox.publish("ContactRequestDeclined", request.id(), new ProfileEvents.ContactRequestDeclined(
                request.id(), request.organisationId(), request.recruiterId(), request.personId()));
        return view(request);
    }

    /** x-protection org:RECRUITER + ownership. */
    @Transactional
    public ContactRequestView withdraw(Caller caller, UUID requestId) {
        Person me = access.activePerson(caller);
        ContactRequest request = mine(me, requestId);
        access.requireRole(request.organisationId(), me, MemberRole.RECRUITER);
        request.withdraw(me.id(), OffsetDateTime.now(clock));
        requests.save(request);
        return view(request);
    }

    @Transactional
    public Page<ContactRequestView> listMine(Caller caller, Direction direction, ContactStatus status,
                                             String cursor, Integer limit) {
        Person me = access.activePerson(caller);
        int max = Cursors.limit(limit);
        return Cursors.page(requests.listFor(me.id(), direction, status, Cursors.decode(cursor), max + 1), max,
                ContactRequest::id).map(this::view);
    }

    @Scheduled(every = "${profile.contact.expiry-check:1h}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    @Transactional
    void expirePending() {
        OffsetDateTime now = OffsetDateTime.now(clock);
        for (ContactRequest r : requests.listPendingExpiredBefore(now, 500)) {
            r.expireIfDue(now);
            requests.save(r);
        }
    }

    // ---------- blocks

    @Transactional
    public Block block(Caller caller, UUID personId, UUID organisationId) {
        Person me = access.activePerson(caller);
        Optional<Block> existing = blocks.find(me.id(), personId, organisationId);
        if (existing.isPresent()) {
            return existing.get();
        }
        Block block = new Block(Ids.newId(), me.id(), personId, organisationId, OffsetDateTime.now(clock));
        blocks.save(block);
        return block;
    }

    @Transactional
    public Page<Block> listBlocks(Caller caller, String cursor, Integer limit) {
        Person me = access.activePerson(caller);
        int max = Cursors.limit(limit);
        return Cursors.page(blocks.listByBlocker(me.id(), Cursors.decode(cursor), max + 1), max, Block::id);
    }

    @Transactional
    public void unblock(Caller caller, UUID blockId) {
        Person me = access.activePerson(caller);
        Block block = blocks.findById(blockId).filter(b -> b.blockerId().equals(me.id()))
                .orElseThrow(() -> Errors.notFound(ProfileErrors.BLOCK_NOT_FOUND, "No block " + blockId));
        blocks.delete(block.id());
    }

    // ---------- helpers

    private ContactRequest mine(Person me, UUID requestId) {
        return requests.findById(requestId).filter(r -> r.involves(me.id()))
                .orElseThrow(() -> Errors.notFound(ProfileErrors.CONTACT_REQUEST_NOT_FOUND, "No request " + requestId));
    }

    private ContactRequestView view(ContactRequest r) {
        return view(r, access.organisation(r.organisationId()).name());
    }

    private ContactRequestView view(ContactRequest r, String organisationName) {
        return new ContactRequestView(r, organisationName);
    }
}
