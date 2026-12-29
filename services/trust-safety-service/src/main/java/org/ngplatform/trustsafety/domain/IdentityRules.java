package org.ngplatform.trustsafety.domain;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * The pass rule of the GitHub identity check (Solution Design, Identity checks): a GitHub account linked through
 * Keycloak, older than the minimum age, not suspended; and the person declared they are 18 or older and accepted the
 * terms (decided on #52). Keycloak lets a GitHub account belong to one platform account only.
 */
public final class IdentityRules {

    private IdentityRules() {
    }

    /** The reasons for failing; empty when the check passes. */
    public static List<IdentityReason> failures(IdentityInputs in, Duration minimumAccountAge, OffsetDateTime now) {
        List<IdentityReason> reasons = new ArrayList<>();
        if (in.githubAccountId() == null) {
            reasons.add(IdentityReason.NO_LINKED_ACCOUNT);
        } else {
            if (in.accountSuspended()) {
                reasons.add(IdentityReason.ACCOUNT_SUSPENDED);
            }
            if (in.accountCreatedAt() == null || in.accountCreatedAt().plus(minimumAccountAge).isAfter(now)) {
                reasons.add(IdentityReason.ACCOUNT_TOO_NEW);
            }
        }
        if (in.adultDeclaredAt() == null) {
            reasons.add(IdentityReason.NO_ADULT_DECLARATION);
        }
        if (in.termsAcceptedAt() == null) {
            reasons.add(IdentityReason.TERMS_NOT_ACCEPTED);
        }
        return List.copyOf(reasons);
    }
}
