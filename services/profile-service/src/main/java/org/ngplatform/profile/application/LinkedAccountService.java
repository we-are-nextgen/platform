package org.ngplatform.profile.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.profile.application.port.LinkedAccountDirectory;
import org.ngplatform.profile.application.port.PersonRepository;
import org.ngplatform.profile.domain.LinkedAccount;
import org.ngplatform.profile.domain.Person;
import org.ngplatform.profile.domain.PersonStatus;
import org.ngplatform.profile.domain.ProfileErrors;

import java.util.List;
import java.util.UUID;

/**
 * Linked repository accounts for the other services: contribution-service matches evidence authors against them
 * (LLD 23.3, account binding) and trust-safety-service uses them for the identity check (D18).
 */
@ApplicationScoped
public class LinkedAccountService {

    private final PersonRepository people;
    private final LinkedAccountDirectory directory;

    @Inject
    public LinkedAccountService(PersonRepository people, LinkedAccountDirectory directory) {
        this.people = people;
        this.directory = directory;
    }

    /** Not transactional: Keycloak is called without holding a database connection. */
    public List<LinkedAccount> forPerson(UUID personId) {
        Person person = people.findById(personId).orElseThrow(() ->
                Errors.notFound(ProfileErrors.PROFILE_NOT_FOUND, "No person " + personId));
        return person.status() == PersonStatus.ERASED ? List.of() : directory.forSubject(person.keycloakSubject());
    }
}
