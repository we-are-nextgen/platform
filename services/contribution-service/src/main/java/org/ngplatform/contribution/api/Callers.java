package org.ngplatform.contribution.api;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import org.ngplatform.platform.security.CurrentCaller;
import org.ngplatform.contribution.application.port.Caller;

/** Builds the use cases' {@link Caller} from the token and the person context (LLD 4). */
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

    private Caller build() {
        return new Caller(current.subject(), current.roles(), current.person());
    }
}
