package org.ngplatform.platform.test;

import org.ngplatform.platform.security.PersonContext;
import org.ngplatform.platform.security.PersonContext.OrganisationAccess;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Builds person contexts for tests, for example an organisation owner or a consenting contributor. */
public final class TestPeople {

    private final UUID personId = UUID.randomUUID();
    private final Set<String> consents = new HashSet<>();
    private final List<OrganisationAccess> organisations = new ArrayList<>();
    private String status = "ACTIVE";

    private TestPeople() {
    }

    public static TestPeople person() {
        return new TestPeople();
    }

    public TestPeople withConsent(String type) {
        consents.add(type);
        return this;
    }

    public TestPeople inOrganisation(UUID organisationId, String role) {
        return inOrganisation(organisationId, role, true);
    }

    /** Membership in an organisation that may not be vetted yet. */
    public TestPeople inOrganisation(UUID organisationId, String role, boolean vetted) {
        organisations.add(new OrganisationAccess(organisationId, role, "BASE", vetted));
        return this;
    }

    public TestPeople suspended() {
        status = "SUSPENDED";
        return this;
    }

    public PersonContext build() {
        return build("subject-" + personId);
    }

    /** With the token subject a test uses in @TestSecurity(user = ...). */
    public PersonContext build(String subject) {
        return new PersonContext(personId, subject, status, "en", consents, organisations);
    }
}
