package org.ngplatform.profile.application;

import org.ngplatform.profile.domain.AccessLevel;
import org.ngplatform.profile.domain.MemberRole;
import org.ngplatform.profile.domain.MembershipStatus;
import org.ngplatform.profile.domain.Organisation;
import org.ngplatform.profile.domain.OrganisationStatus;
import org.ngplatform.profile.domain.OrganisationType;
import org.ngplatform.profile.domain.Person;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Read models returned by the use cases; the API layer maps them to the generated models. */
public final class Views {

    private Views() {
    }

    public record MeView(Person person, List<MembershipSummaryView> organisations, Set<String> roles) {
    }

    public record MembershipSummaryView(UUID membershipId, UUID organisationId, String organisationName,
                                        MemberRole role, MembershipStatus status) {
    }

    /** Full view for members and staff; visitors get the summary only (full = false). */
    public record OrganisationView(Organisation organisation, AccessLevel accessLevel, boolean full) {
    }

    /** Public, cacheable summary of an organisation (cache profile.organisation-summary). */
    public record OrganisationSummary(UUID id, String name, OrganisationType type, String country, String website,
                                      String description, OrganisationStatus status) {

        public static OrganisationSummary of(Organisation o) {
            return new OrganisationSummary(o.id(), o.name(), o.type(), o.country(), o.website(), o.description(),
                    o.status());
        }
    }
}
