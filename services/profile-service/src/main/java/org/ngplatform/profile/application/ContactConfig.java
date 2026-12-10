package org.ngplatform.profile.application;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.time.Duration;

/** Contact request limits (LLD 23.1); defaults accepted in D40. */
@ConfigMapping(prefix = "profile.contact")
public interface ContactConfig {

    /** No new request after a decline for this long. */
    @WithDefault("P90D")
    Duration cooldown();

    /** Requests one recruiter may send in 7 days. */
    @WithDefault("20")
    int weeklyLimit();

    /** Pending requests expire after this long. */
    @WithDefault("P30D")
    Duration expiry();
}
