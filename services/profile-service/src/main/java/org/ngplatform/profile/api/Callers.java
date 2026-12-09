package org.ngplatform.profile.api;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import org.ngplatform.platform.security.CurrentCaller;
import org.ngplatform.profile.application.port.Caller;
import org.ngplatform.profile.domain.Persona;

import java.util.Arrays;
import java.util.Locale;

/** Builds the use cases' {@link Caller} from the token (LLD 4). */
@RequestScoped
public class Callers {

    private final CurrentCaller current;

    @Inject
    public Callers(CurrentCaller current) {
        this.current = current;
    }

    /** The signed-in caller; UNAUTHENTICATED when anonymous. */
    public Caller required() {
        current.requireAuthenticated();
        return build();
    }

    /** The caller, or null for an anonymous visitor (public operations). */
    public Caller optional() {
        return current.isAnonymous() ? null : build();
    }

    public CurrentCaller current() {
        return current;
    }

    private Caller build() {
        String name = current.claim("name").or(() -> current.claim("preferred_username")).orElse(null);
        Persona persona = current.claim("persona")
                .map(p -> p.toUpperCase(Locale.ROOT))
                .filter(p -> Arrays.stream(Persona.values()).anyMatch(v -> v.name().equals(p)))
                .map(Persona::valueOf)
                .orElse(null);
        return new Caller(current.subject(), name, current.claim("email").orElse(null), persona,
                current.claim("locale").orElse(null), current.roles());
    }
}
