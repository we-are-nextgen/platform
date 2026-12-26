package org.ngplatform.repo.api;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import org.ngplatform.platform.security.CurrentCaller;
import org.ngplatform.repo.application.port.Caller;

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
        return new Caller(current.subject(), current.roles(), current.person());
    }
}
