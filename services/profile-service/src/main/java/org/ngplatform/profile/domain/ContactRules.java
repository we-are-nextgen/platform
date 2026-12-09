package org.ngplatform.profile.domain;

import org.ngplatform.platform.errors.Errors;

import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * The checks of LLD 23.1 for a new contact request, in the order the specification lists them. The limits are
 * configuration with the defaults accepted in D40: 90-day cooldown after a decline, 20 requests per recruiter in
 * 7 days, expiry after 30 days.
 */
public record ContactRules(Duration cooldown, int weeklyLimit, Duration expiry) {

    /** Facts gathered by the use case before the check. */
    public record Facts(boolean organisationVetted, boolean senderIsRecruiter, boolean personConsents,
                        boolean blocked, boolean pendingExists, OffsetDateTime lastDeclinedAt,
                        long sentInLastWeek, OffsetDateTime oldestInLastWeek) {
    }

    public void check(Facts f, OffsetDateTime now) {
        if (!f.organisationVetted()) {
            throw Errors.conflict(ProfileErrors.ORGANISATION_NOT_VETTED, "The organisation is not vetted");
        }
        if (!f.senderIsRecruiter()) {
            throw Errors.forbidden("FORBIDDEN", "The RECRUITER role in the organisation is required");
        }
        if (!f.personConsents()) {
            throw Errors.forbidden(ProfileErrors.CONTACT_NOT_ALLOWED, "The person has not opted in to contact");
        }
        if (f.blocked()) {
            throw Errors.forbidden(ProfileErrors.BLOCKED, "Contact is blocked");
        }
        if (f.pendingExists()) {
            throw Errors.conflict(ProfileErrors.CONTACT_ALREADY_PENDING, "A request is already pending");
        }
        if (f.lastDeclinedAt() != null && f.lastDeclinedAt().plus(cooldown).isAfter(now)) {
            long wait = Duration.between(now, f.lastDeclinedAt().plus(cooldown)).toSeconds();
            throw Errors.rateLimited(ProfileErrors.CONTACT_COOLDOWN, (int) Math.min(wait, Integer.MAX_VALUE),
                    "The person declined a request recently");
        }
        if (f.sentInLastWeek() >= weeklyLimit) {
            long wait = f.oldestInLastWeek() == null ? Duration.ofDays(7).toSeconds()
                    : Math.max(1, Duration.between(now, f.oldestInLastWeek().plusDays(7)).toSeconds());
            throw Errors.rateLimited(ProfileErrors.CONTACT_WEEKLY_LIMIT, (int) wait, "Weekly limit reached");
        }
    }
}
