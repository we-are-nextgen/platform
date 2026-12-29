package org.ngplatform.trustsafety.infrastructure.clients;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.faulttolerance.exceptions.TimeoutException;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.SharedErrorCodes;
import org.ngplatform.trustsafety.application.port.IdentitySources;
import org.ngplatform.trustsafety.domain.IdentityInputs;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * The identity check's inputs from profile-service and repo-integration-service. A 404 for the account's signals
 * means GitHub no longer shows it; any other failure is DEPENDENCY_UNAVAILABLE, never a failed check.
 */
@ApplicationScoped
public class RemoteIdentitySources implements IdentitySources {

    static final String GITHUB = "GITHUB";
    static final int RETRY_AFTER_SECONDS = 30;

    private final ProfileClient profile;
    private final RepoClient repo;

    @Inject
    public RemoteIdentitySources(@RestClient ProfileClient profile, @RestClient RepoClient repo) {
        this.profile = profile;
        this.repo = repo;
    }

    @Override
    public IdentityInputs inputs(UUID personId) {
        try {
            var context = profile.context(personId);
            var linked = profile.linkedAccounts(personId);
            Long github = linked == null || linked.accounts() == null ? null : linked.accounts().stream()
                    .filter(a -> GITHUB.equals(a.provider())).map(ProfileClient.LinkedAccountDto::externalAccountId)
                    .filter(Objects::nonNull).findFirst().orElse(null);
            OffsetDateTime createdAt = null;
            boolean suspended = false;
            if (github != null) {
                try {
                    var signals = repo.signals(github);
                    createdAt = signals.accountCreatedAt();
                    suspended = Boolean.TRUE.equals(signals.suspended());
                } catch (WebApplicationException e) {
                    if (e.getResponse().getStatus() != 404) {
                        throw e;
                    }
                    suspended = true;
                }
            }
            return new IdentityInputs(context.adultDeclaredAt(), context.termsAcceptedAt(), github, createdAt,
                    suspended);
        } catch (WebApplicationException | ProcessingException | TimeoutException e) {
            throw Errors.unavailable(SharedErrorCodes.DEPENDENCY_UNAVAILABLE, RETRY_AFTER_SECONDS,
                    "profile-service or repo-integration-service is unavailable");
        }
    }
}
