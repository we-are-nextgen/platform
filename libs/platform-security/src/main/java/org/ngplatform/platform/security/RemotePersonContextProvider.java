package org.ngplatform.platform.security;

import io.quarkus.arc.DefaultBean;
import io.quarkus.arc.properties.IfBuildProperty;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.faulttolerance.CircuitBreaker;
import org.eclipse.microprofile.faulttolerance.Fallback;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.eclipse.microprofile.faulttolerance.Timeout;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Loads the person context from profile-service for every service but profile-service itself (LLD 4).
 * Results are kept for platform.person-context.cache-ttl (60 seconds) per pod. A person profile-service does not
 * know (404) has no context; when profile-service is unavailable the caller also gets no context, so organisation
 * role checks fail closed. Timeout 2 s, one retry, circuit breaker at 50 % failures in 20 calls (LLD 4).
 */
@DefaultBean
@IfBuildProperty(name = PersonContextProvider.SOURCE, stringValue = "remote")
@ApplicationScoped
public class RemotePersonContextProvider implements PersonContextProvider {

    private static final Logger LOG = Logger.getLogger(RemotePersonContextProvider.class);

    private final ProfileContextClient client;
    private final ExpiringCache<String, Optional<PersonContext>> cache;

    @Inject
    public RemotePersonContextProvider(@RestClient ProfileContextClient client,
                                       @ConfigProperty(name = "platform.person-context.cache-ttl", defaultValue = "PT60S")
                                       Duration ttl,
                                       @ConfigProperty(name = "platform.person-context.cache-size", defaultValue = "10000")
                                       int size) {
        this.client = client;
        this.cache = new ExpiringCache<>(ttl, size, Clock.systemUTC());
    }

    @Override
    @Timeout(2000)
    @Retry(maxRetries = 1, abortOn = WebApplicationException.class)
    @CircuitBreaker(requestVolumeThreshold = 20, failureRatio = 0.5, skipOn = WebApplicationException.class)
    @Fallback(fallbackMethod = "unavailable", skipOn = WebApplicationException.class)
    public Optional<PersonContext> findBySubject(String keycloakSubject) {
        Optional<Optional<PersonContext>> cached = cache.get(keycloakSubject);
        if (cached.isPresent()) {
            return cached.get();
        }
        Optional<PersonContext> loaded;
        try {
            loaded = Optional.of(toContext(client.bySubject(keycloakSubject)));
        } catch (WebApplicationException e) {
            if (e.getResponse() == null || e.getResponse().getStatus() != 404) {
                throw e;
            }
            loaded = Optional.empty();
        }
        cache.put(keycloakSubject, loaded);
        return loaded;
    }

    /** Drops a cached context, for example on ConsentChanged or MembershipChanged. */
    public void invalidate(String keycloakSubject) {
        cache.invalidate(keycloakSubject);
    }

    Optional<PersonContext> unavailable(String keycloakSubject) {
        LOG.warnf("profile-service unavailable; no person context for %s", keycloakSubject);
        return Optional.empty();
    }

    static PersonContext toContext(ProfileContextClient.PersonContextDto dto) {
        Set<String> consents = dto.consents() == null ? Set.of() : dto.consents().stream()
                .filter(c -> Boolean.TRUE.equals(c.granted())).map(ProfileContextClient.ConsentDto::type)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        List<PersonContext.OrganisationAccess> orgs = dto.organisations() == null ? List.of() : dto.organisations()
                .stream()
                .map(o -> new PersonContext.OrganisationAccess(o.organisationId(), o.role(), o.level(),
                        Boolean.TRUE.equals(o.vetted())))
                .toList();
        return new PersonContext(dto.personId(), dto.keycloakSubject(), dto.status(), dto.locale(), consents, orgs);
    }
}
