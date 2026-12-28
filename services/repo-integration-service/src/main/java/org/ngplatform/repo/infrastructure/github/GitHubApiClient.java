package org.ngplatform.repo.infrastructure.github;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.rest.client.annotation.ClientHeaderParam;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/**
 * The GitHub REST API calls this service makes. No platform token filter: GitHub gets the App's JWT or an
 * installation token, passed in per call. Answers come back as responses, so the adapter reads status and headers.
 */
@RegisterRestClient(configKey = "github")
@ClientHeaderParam(name = "Accept", value = "application/vnd.github+json")
@ClientHeaderParam(name = "X-GitHub-Api-Version", value = "2022-11-28")
@ClientHeaderParam(name = "User-Agent", value = "repo-integration-service")
public interface GitHubApiClient {

    @POST
    @Path("/app/installations/{installationId}/access_tokens")
    @Produces("application/vnd.github+json")
    Response createInstallationToken(@PathParam("installationId") long installationId,
                                     @HeaderParam("Authorization") String appJwt);

    @GET
    @Path("/installation/repositories")
    @Produces("application/vnd.github+json")
    Response installationRepositories(@HeaderParam("Authorization") String installationToken,
                                      @QueryParam("per_page") int perPage, @QueryParam("page") int page);

    @GET
    @Path("/repositories/{repositoryId}")
    @Produces("application/vnd.github+json")
    Response repository(@HeaderParam("Authorization") String installationToken,
                        @PathParam("repositoryId") long repositoryId);
}
