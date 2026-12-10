package org.ngplatform.profile.application.port;

import org.ngplatform.profile.domain.Person;

import java.util.Optional;
import java.util.UUID;

public interface PersonRepository {

    Optional<Person> findById(UUID id);

    Optional<Person> findBySubject(String keycloakSubject);

    /** Inserts or updates, appends new consent rows, and sets the person's new version. */
    void save(Person person);
}
