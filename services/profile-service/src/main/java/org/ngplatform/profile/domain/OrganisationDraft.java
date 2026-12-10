package org.ngplatform.profile.domain;

/** Fields of a new organisation, or changes to one (null = unchanged when updating). */
public record OrganisationDraft(String name, OrganisationType type, String registrationNumber, String country,
                                String website, String description) {
}
