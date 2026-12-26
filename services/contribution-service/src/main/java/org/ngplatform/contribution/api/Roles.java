package org.ngplatform.contribution.api;

/** Keycloak realm roles used by the x-protection levels (LLD 5). */
public final class Roles {

    public static final String CONTRIBUTOR = "contributor";
    public static final String PLATFORM_ADMIN = "platform-admin";
    public static final String MODERATOR = "moderator";
    public static final String SERVICE = "service";

    private Roles() {
    }
}
