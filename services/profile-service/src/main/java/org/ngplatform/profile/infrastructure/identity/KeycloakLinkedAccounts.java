package org.ngplatform.profile.infrastructure.identity;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.faulttolerance.Fallback;
import org.eclipse.microprofile.faulttolerance.Timeout;
import org.jboss.logging.Logger;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.representations.idm.FederatedIdentityRepresentation;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.SharedErrorCodes;
import org.ngplatform.profile.application.port.LinkedAccountDirectory;
import org.ngplatform.profile.domain.LinkedAccount;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Reads federated identities through the Keycloak admin API. The service account needs only the realm-management
 * role view-users. Identity provider aliases in the realm are "github" and "gitlab".
 */
@ApplicationScoped
public class KeycloakLinkedAccounts implements LinkedAccountDirectory {

    private static final Logger LOG = Logger.getLogger(KeycloakLinkedAccounts.class);
    private static final int RETRY_AFTER_SECONDS = 30;

    private final Instance<Keycloak> keycloak;
    private final String realm;

    @Inject
    public KeycloakLinkedAccounts(Instance<Keycloak> keycloak,
                                  @ConfigProperty(name = "quarkus.keycloak.admin-client.realm") String realm) {
        this.keycloak = keycloak;
        this.realm = realm;
    }

    @Override
    @Timeout(5000)
    @Fallback(fallbackMethod = "unavailable")
    public List<LinkedAccount> forSubject(String keycloakSubject) {
        try {
            return keycloak.get().realm(realm).users().get(keycloakSubject).getFederatedIdentity().stream()
                    .flatMap(f -> toAccount(f).stream()).toList();
        } catch (WebApplicationException e) {
            if (isUnknownUser(e)) {
                return List.of();
            }
            throw e;
        }
    }

    /** Only "User not found" means no accounts; a 404 for a wrong realm or address is a failure like any other. */
    private static boolean isUnknownUser(WebApplicationException e) {
        return e.getResponse().getStatus() == 404
                && String.valueOf(e.getResponse().readEntity(String.class)).contains("User not found");
    }

    List<LinkedAccount> unavailable(String keycloakSubject, Throwable cause) {
        LOG.errorf(cause, "Linked accounts of %s could not be read from Keycloak", keycloakSubject);
        throw Errors.unavailable(SharedErrorCodes.DEPENDENCY_UNAVAILABLE, RETRY_AFTER_SECONDS,
                "Linked accounts cannot be read right now");
    }

    static Optional<LinkedAccount> toAccount(FederatedIdentityRepresentation identity) {
        return Stream.of(LinkedAccount.Provider.values())
                .filter(p -> p.name().toLowerCase(Locale.ROOT).equals(identity.getIdentityProvider())).findFirst()
                .map(p -> new LinkedAccount(p, Long.parseLong(identity.getUserId()), identity.getUserName()));
    }
}
