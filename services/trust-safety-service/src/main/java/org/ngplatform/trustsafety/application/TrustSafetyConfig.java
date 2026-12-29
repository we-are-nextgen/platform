package org.ngplatform.trustsafety.application;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.time.Duration;
import java.util.Set;

/** Limits and periods of trust-safety-service (LLD 23.7, D40); defaults here and in application.properties. */
@ConfigMapping(prefix = "trust-safety")
public interface TrustSafetyConfig {

    Identity identity();

    Reports reports();

    Jobs jobs();

    interface Identity {
        /** A GitHub account younger than this fails the check (Solution Design: proposed 90 days). */
        @WithDefault("P90D")
        Duration minimumAccountAge();

        /** A failed check can run again after this period. */
        @WithDefault("P1D")
        Duration retryAfter();
    }

    interface Reports {
        /** Reports one person may file in 24 hours. */
        @WithDefault("10")
        int dailyLimit();

        /** Categories that open a HIGH priority case (specification: scams, harassment, safety). */
        @WithDefault("SCAM,HARASSMENT,SAFETY")
        Set<String> highPriority();
    }

    interface Jobs {
        /** When expired sanctions are ended. */
        String cron();

        @WithDefault("500")
        int batch();
    }
}
