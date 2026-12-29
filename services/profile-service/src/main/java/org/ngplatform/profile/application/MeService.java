package org.ngplatform.profile.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.platform.rest.ETags;
import org.ngplatform.profile.application.Views.MeView;
import org.ngplatform.profile.application.Views.MembershipSummaryView;
import org.ngplatform.profile.application.events.ProfileEvents;
import org.ngplatform.profile.application.port.Caller;
import org.ngplatform.profile.application.port.IdentityAdmin;
import org.ngplatform.profile.application.port.LinkedAccountDirectory;
import org.ngplatform.profile.application.port.MembershipRepository;
import org.ngplatform.profile.application.port.OrganisationRepository;
import org.ngplatform.profile.application.port.PersonRepository;
import org.ngplatform.profile.domain.Consent;
import org.ngplatform.profile.domain.ConsentType;
import org.ngplatform.profile.domain.LinkedAccount;
import org.ngplatform.profile.domain.Organisation;
import org.ngplatform.profile.domain.Person;
import org.ngplatform.profile.domain.PersonStatus;
import org.ngplatform.profile.domain.ProfileErrors;
import org.ngplatform.profile.domain.ProfileUpdate;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** The caller's own profile: first sign-in, updates, consents and erasure (LLD 23.1). */
@ApplicationScoped
public class MeService {

    private final PersonRepository people;
    private final MembershipRepository memberships;
    private final OrganisationRepository organisations;
    private final ProfileAccess access;
    private final Outbox outbox;
    private final IdentityAdmin identity;
    private final LinkedAccountDirectory linkedAccounts;
    private final Clock clock;
    private final String defaultTimeZone;

    @Inject
    public MeService(PersonRepository people, MembershipRepository memberships, OrganisationRepository organisations,
                     ProfileAccess access,
                     @PlatformModule("profile") Outbox outbox, IdentityAdmin identity,
                     LinkedAccountDirectory linkedAccounts, Clock clock,
                     @ConfigProperty(name = "profile.default-time-zone", defaultValue = "Europe/Amsterdam")
                     String defaultTimeZone) {
        this.people = people;
        this.memberships = memberships;
        this.organisations = organisations;
        this.access = access;
        this.outbox = outbox;
        this.identity = identity;
        this.linkedAccounts = linkedAccounts;
        this.clock = clock;
        this.defaultTimeZone = defaultTimeZone;
    }

    /** GET /me: returns the profile, creating it from the token on the first sign-in. */
    @Transactional
    public MeView getOrRegister(Caller caller) {
        Person person = people.findBySubject(caller.subject()).orElseGet(() -> register(caller));
        person.requireActive();
        return view(person, caller);
    }

    @Transactional
    public MeView update(Caller caller, String ifMatch, ProfileUpdate update) {
        Person person = access.activePerson(caller);
        ETags.requireMatch(ifMatch, person.version());
        String oldLocale = person.locale();
        boolean completed = person.update(update, now());
        people.save(person);
        if (completed) {
            outbox.publish("ProfileCompleted", person.id(), new ProfileEvents.ProfileCompleted(
                    person.id(), person.domainId(), person.jobRoleIds(), person.profileCompletedAt()));
        }
        if (!Objects.equals(oldLocale, person.locale())) {
            identity.setLocale(person.keycloakSubject(), person.locale());
        }
        return view(person, caller);
    }

    /** PUT /me/consents: returns every consent after the change. */
    @Transactional
    public List<Consent> updateConsents(Caller caller, Map<ConsentType, Boolean> decisions) {
        Person person = access.activePerson(caller);
        List<Consent> changed = person.changeConsents(decisions, now());
        people.save(person);
        for (Consent c : changed) {
            outbox.publish("ConsentChanged", person.id(),
                    new ProfileEvents.ConsentChanged(person.id(), c.type(), c.granted(), c.changedAt()));
        }
        return person.consents();
    }

    /**
     * DELETE /me (step-up checked by the API layer). The person's GitHub accounts are read from Keycloak first and
     * named in PersonErased, so other services can erase what they hold about those accounts. When Keycloak cannot
     * be read, nothing is erased and the caller gets DEPENDENCY_UNAVAILABLE: erasing without them would leave that
     * data behind for good.
     */
    @Transactional
    public void erase(Caller caller) {
        Person person = people.findBySubject(caller.subject())
                .orElseThrow(() -> Errors.notFound(ProfileErrors.PROFILE_NOT_FOUND, "No profile for this account"));
        if (person.status() == PersonStatus.ERASED) {
            return;
        }
        List<Long> gitHubAccounts = linkedAccounts.forSubject(person.keycloakSubject()).stream()
                .filter(a -> a.provider() == LinkedAccount.Provider.GITHUB)
                .map(LinkedAccount::externalAccountId).distinct().toList();
        OffsetDateTime now = now();
        person.erase(now);
        people.save(person);
        memberships.listActiveByPerson(person.id()).forEach(m -> {
            m.remove();
            memberships.save(m);
        });
        outbox.publish("PersonErased", person.id(), new ProfileEvents.PersonErased(person.id(), now, gitHubAccounts));
        identity.disableUser(person.keycloakSubject());
    }

    /** GET /people/{id}: only active people who granted PUBLIC_PROFILE. */
    @Transactional
    public Person publicProfile(UUID personId) {
        return people.findById(personId)
                .filter(p -> p.status() == PersonStatus.ACTIVE)
                .filter(p -> p.hasConsent(ConsentType.PUBLIC_PROFILE))
                .orElseThrow(() -> Errors.notFound(ProfileErrors.PROFILE_NOT_FOUND, "No public profile " + personId));
    }

    private Person register(Caller caller) {
        OffsetDateTime now = now();
        Person person = Person.register(Ids.newId(), caller.subject(), caller.displayName(), caller.persona(),
                caller.locale() == null ? "en" : caller.locale(), defaultTimeZone, now);
        people.save(person);
        outbox.publish("PersonRegistered", person.id(),
                new ProfileEvents.PersonRegistered(person.id(), person.persona(), person.locale(), now));
        return person;
    }

    private MeView view(Person person, Caller caller) {
        List<MembershipSummaryView> orgs = memberships.listOpenByPerson(person.id(), null, 100).stream()
                .map(m -> new MembershipSummaryView(m.id(), m.organisationId(),
                        organisations.findById(m.organisationId()).map(Organisation::name).orElse(""),
                        m.role(), m.status()))
                .toList();
        return new MeView(person, orgs, caller.roles());
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }
}
