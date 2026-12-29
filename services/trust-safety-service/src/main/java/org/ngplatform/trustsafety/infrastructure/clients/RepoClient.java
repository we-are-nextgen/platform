package org.ngplatform.trustsafety.infrastructure.clients;

import io.quarkus.oidc.client.filter.OidcClientFilter;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import java.time.OffsetDateTime;

/**
 * repo-integration-service getAccountSignals (services/repo-integration-service/contracts/openapi.yaml),
 * x-protection service: public data of a GitHub account, for the identity check only.
 */
@RegisterRestClient(configKey = "repo-integration-service")
@OidcClientFilter
@Path("/internal/v1/accounts")
public interface RepoClient {

    @GET
    @Path("/{externalAccountId}/signals")
    @Produces(MediaType.APPLICATION_JSON)
    SignalsDto signals(@PathParam("externalAccountId") long externalAccountId);

    record SignalsDto(Long externalAccountId, String login, OffsetDateTime accountCreatedAt, Boolean suspended,
                      Integer publicRepos, OffsetDateTime fetchedAt) {
    }
}
