package org.ngplatform.platform.security;

import io.quarkus.oidc.client.filter.OidcClientFilter;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import java.util.List;
import java.util.UUID;

/**
 * profile-service's GET /internal/v1/people/by-subject/{subject}/context (its openapi.yaml, operation
 * getPersonContextBySubject). Hand-written here because it is the one profile-service call every service makes;
 * the shape is the contract's PersonContext schema. Calls carry the service's client-credentials token.
 */
@RegisterRestClient(configKey = "profile-service")
@OidcClientFilter
@Path("/internal/v1/people")
public interface ProfileContextClient {

    @GET
    @Path("/by-subject/{subject}/context")
    @Produces(MediaType.APPLICATION_JSON)
    PersonContextDto bySubject(@PathParam("subject") String subject);

    record PersonContextDto(UUID personId, String keycloakSubject, String status, String locale,
                            List<ConsentDto> consents, List<OrganisationAccessDto> organisations) {
    }

    record ConsentDto(String type, Boolean granted) {
    }

    record OrganisationAccessDto(UUID organisationId, String role, String level, Boolean vetted) {
    }
}
