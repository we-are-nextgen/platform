package org.ngplatform.contribution.infrastructure.clients;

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
 * profile-service {@code getLinkedAccounts} (services/profile-service/contracts/openapi.yaml), x-protection
 * service: called with this service's client-credentials token. Written from the contract, as platform-security's
 * ProfileContextClient is, until the generated clients are in use.
 */
@RegisterRestClient(configKey = "profile-service")
@OidcClientFilter
@Path("/internal/v1/people")
public interface ProfileLinkedAccountsClient {

    @GET
    @Path("/{personId}/linked-accounts")
    @Produces(MediaType.APPLICATION_JSON)
    LinkedAccountsDto linkedAccounts(@PathParam("personId") UUID personId);

    record LinkedAccountsDto(UUID personId, List<LinkedAccountDto> accounts) {
    }

    record LinkedAccountDto(String provider, Long externalAccountId, String login) {
    }
}
