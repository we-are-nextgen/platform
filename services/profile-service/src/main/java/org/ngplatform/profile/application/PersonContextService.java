package org.ngplatform.profile.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.security.PersonContext;
import org.ngplatform.profile.application.port.AccessLevelRepository;
import org.ngplatform.profile.application.port.MembershipRepository;
import org.ngplatform.profile.application.port.OrganisationRepository;
import org.ngplatform.profile.application.port.PersonRepository;
import org.ngplatform.profile.domain.AccessLevelGrant;
import org.ngplatform.profile.domain.Consent;
import org.ngplatform.profile.domain.OrganisationStatus;
import org.ngplatform.profile.domain.Person;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Builds the person context every service uses (LLD 4): status, consents granted, and active organisation
 * memberships with role, access level and vetting. Served on GET /internal/v1/people/{personId}/context and
 * used locally by profile-service's own identity augmentor.
 */
@ApplicationScoped
public class PersonContextService {

    private final PersonRepository people;
    private final MembershipRepository memberships;
    private final OrganisationRepository organisations;
    private final AccessLevelRepository accessLevels;
    private final Clock clock;

    @Inject
    public PersonContextService(PersonRepository people, MembershipRepository memberships,
                                OrganisationRepository organisations, AccessLevelRepository accessLevels, Clock clock) {
        this.people = people;
        this.memberships = memberships;
        this.organisations = organisations;
        this.accessLevels = accessLevels;
        this.clock = clock;
    }

    @Transactional
    public Optional<PersonContext> bySubject(String keycloakSubject) {
        return people.findBySubject(keycloakSubject).map(this::context);
    }

    @Transactional
    public Optional<PersonContext> byId(UUID personId) {
        return people.findById(personId).map(this::context);
    }

    /**
     * The context served to other services on the internal API, with the adult declaration and terms acceptance
     * that trust-safety-service's identity check needs (#52, #54). The shared {@link PersonContext} stays as it is.
     */
    public record Internal(PersonContext context, OffsetDateTime adultDeclaredAt, OffsetDateTime termsAcceptedAt) {
    }

    @Transactional
    public Optional<Internal> internalById(UUID personId) {
        return people.findById(personId).map(this::internal);
    }

    @Transactional
    public Optional<Internal> internalBySubject(String keycloakSubject) {
        return people.findBySubject(keycloakSubject).map(this::internal);
    }

    private Internal internal(Person person) {
        return new Internal(context(person), person.adultDeclaredAt(), person.termsAcceptedAt());
    }

    private PersonContext context(Person person) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        var orgs = memberships.listActiveByPerson(person.id()).stream()
                .map(m -> new PersonContext.OrganisationAccess(
                        m.organisationId(),
                        m.role().name(),
                        AccessLevelGrant.current(accessLevels.all(m.organisationId()), now).name(),
                        organisations.findById(m.organisationId())
                                .map(o -> o.status() == OrganisationStatus.VETTED).orElse(false)))
                .toList();
        var consents = person.consents().stream().filter(Consent::granted)
                .map(c -> c.type().name()).collect(Collectors.toSet());
        return new PersonContext(person.id(), person.keycloakSubject(), person.status().name(), person.locale(),
                consents, orgs);
    }
}
