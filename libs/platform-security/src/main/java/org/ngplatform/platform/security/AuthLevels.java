package org.ngplatform.platform.security;

import java.util.List;

/**
 * Authentication levels carried in the token's acr claim (LLD 4, step-up). Levels are ordered;
 * a token satisfies a required level when its level is the same or stronger.
 */
public final class AuthLevels {

    /** Ordered from weakest to strongest. Matches the Keycloak realm's authentication flows. */
    public static final List<String> ORDER = List.of("0", "1", "aal1", "aal2", "step-up");

    public static final String STEP_UP = "step-up";

    private AuthLevels() {
    }

    public static boolean satisfies(String tokenAcr, String required) {
        if (required == null || required.isBlank()) {
            return true;
        }
        if (tokenAcr == null) {
            return false;
        }
        int have = ORDER.indexOf(tokenAcr);
        int need = ORDER.indexOf(required);
        if (need < 0) {
            return tokenAcr.equals(required);
        }
        return have >= need;
    }
}
