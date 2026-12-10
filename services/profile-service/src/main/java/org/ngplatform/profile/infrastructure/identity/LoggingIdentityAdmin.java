package org.ngplatform.profile.infrastructure.identity;

import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;
import org.ngplatform.profile.application.port.IdentityAdmin;

/**
 * Placeholder adapter: logs the Keycloak admin calls instead of making them. The Keycloak admin client
 * adapter (quarkus-keycloak-admin-rest-client, LLD 11) replaces it in a follow-up pull request; it needs a
 * service account with manage-users in the realm, which is an infrastructure change.
 */
@DefaultBean
@ApplicationScoped
public class LoggingIdentityAdmin implements IdentityAdmin {

    private static final Logger LOG = Logger.getLogger(LoggingIdentityAdmin.class);

    @Override
    public void setLocale(String keycloakSubject, String locale) {
        LOG.infof("Keycloak admin not connected: would set locale %s for user %s", locale, keycloakSubject);
    }

    @Override
    public void disableUser(String keycloakSubject) {
        LOG.warnf("Keycloak admin not connected: would disable user %s", keycloakSubject);
    }
}
