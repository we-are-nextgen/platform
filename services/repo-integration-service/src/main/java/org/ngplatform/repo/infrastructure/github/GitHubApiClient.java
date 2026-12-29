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

    @GET
    @Path("/user/{accountId}")
    @Produces("application/vnd.github+json")
    Response user(@HeaderParam("Authorization") String installationToken, @PathParam("accountId") long accountId);

    @GET
    @Path("/repositories/{repositoryId}/pulls/{number}")
    @Produces("application/vnd.github+json")
    Response pullRequest(@HeaderParam("Authorization") String installationToken,
                         @PathParam("repositoryId") long repositoryId, @PathParam("number") long number);

    @GET
    @Path("/repositories/{repositoryId}/pulls/{number}/reviews/{reviewId}")
    @Produces("application/vnd.github+json")
    Response review(@HeaderParam("Authorization") String installationToken,
                    @PathParam("repositoryId") long repositoryId, @PathParam("number") long number,
                    @PathParam("reviewId") long reviewId);

    @GET
    @Path("/repositories/{repositoryId}/commits/{sha}")
    @Produces("application/vnd.github+json")
    Response commit(@HeaderParam("Authorization") String installationToken,
                    @PathParam("repositoryId") long repositoryId, @PathParam("sha") String sha);

    /** {@code basehead} is {@code base...head}; GitHub lists up to 250 commits of the range. */
    @GET
    @Path("/repositories/{repositoryId}/compare/{basehead}")
    @Produces("application/vnd.github+json")
    Response compare(@HeaderParam("Authorization") String installationToken,
                     @PathParam("repositoryId") long repositoryId, @PathParam("basehead") String basehead);

    @GET
    @Path("/repositories/{repositoryId}/issues/{number}")
    @Produces("application/vnd.github+json")
    Response issue(@HeaderParam("Authorization") String installationToken,
                   @PathParam("repositoryId") long repositoryId, @PathParam("number") long number);
}
