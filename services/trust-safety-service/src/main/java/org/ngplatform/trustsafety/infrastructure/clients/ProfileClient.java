package org.ngplatform.trustsafety.infrastructure.clients;

import io.quarkus.oidc.client.filter.OidcClientFilter;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * profile-service getPersonContext and getLinkedAccounts (services/profile-service/contracts/openapi.yaml),
 * x-protection service: called with this service's client-credentials token. Only the fields the identity check
 * reads; the rest of each answer is ignored.
 */
@RegisterRestClient(configKey = "profile-service")
@OidcClientFilter
@Path("/internal/v1/people")
public interface ProfileClient {

    @GET
    @Path("/{personId}/context")
    @Produces(MediaType.APPLICATION_JSON)
    ContextDto context(@PathParam("personId") UUID personId);

    @GET
    @Path("/{personId}/linked-accounts")
    @Produces(MediaType.APPLICATION_JSON)
    LinkedAccountsDto linkedAccounts(@PathParam("personId") UUID personId);

    /** adultDeclaredAt and termsAcceptedAt were added for this check (#54). */
    record ContextDto(UUID personId, String status, OffsetDateTime adultDeclaredAt, OffsetDateTime termsAcceptedAt) {
    }

    record LinkedAccountsDto(UUID personId, List<LinkedAccountDto> accounts) {
    }

    record LinkedAccountDto(String provider, Long externalAccountId, String login) {
    }
}
