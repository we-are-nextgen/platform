package org.ngplatform.reward.application;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.time.Duration;
import java.util.Optional;

/** reward.* settings (LLD 23.6; D40 defaults). */
@ConfigMapping(prefix = "reward")
public interface RewardConfig {

    /** The lowest attestation level that earns a reward. */
    @WithDefault("2")
    int minLevel();

    /** Codes expiring within this many days are never accepted or assigned. */
    @WithDefault("30")
    int minimumUsableDays();

    /** DELIVERED becomes FULFILLED when this period passes without a problem report. */
    @WithDefault("P14D")
    Duration fulfilAfter();

    /** DELIVERED becomes EXPIRED when the unclaimed code expired this long ago. */
    @WithDefault("P30D")
    Duration expireAfter();

    Upload upload();

    Codes codes();

    Jobs jobs();

    interface Upload {
        @WithDefault("5000")
        int maxCodes();
    }

    /** The key-encryption key: an environment variable for now, Vault later (#45). */
    interface Codes {
        /** Base64 of 32 bytes (AES-256). */
        String kek();

        String kekId();

        /** Keys of earlier versions, still able to unwrap codes stored with them: id=base64,id=base64. */
        Optional<String> previousKeks();
    }

    interface Jobs {
        String cron();

        @WithDefault("500")
        int batch();
    }
}
