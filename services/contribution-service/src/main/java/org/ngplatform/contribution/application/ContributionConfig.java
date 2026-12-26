package org.ngplatform.contribution.application;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import org.ngplatform.contribution.domain.ProjectState;

import java.time.Duration;
import java.util.Set;

/** contribution-service limits and periods (LLD 23.3; defaults accepted with D40). */
@ConfigMapping(prefix = "contribution")
public interface ContributionConfig {

    /** Skill tags per contribution (LLD 23.3, proposed 5). */
    @WithDefault("5")
    int maxSkills();

    Submission submission();

    Attestation attestation();

    Integrity integrity();

    Cache cache();

    interface Submission {

        /** Submissions per contributor in one period (LLD 23.3 rate limit: 20 a day). */
        @WithDefault("20")
        int limit();

        @WithDefault("P1D")
        Duration period();

        /** Project states in which contributions are taken; any other state answers PROJECT_NOT_ACTIVE. */
        @WithDefault("OPEN,IN_PROGRESS")
        Set<ProjectState> projectStates();
    }

    interface Attestation {

        /**
         * The launch exception (LLD 23.3): the owner of a project of a VETTED organisation may attest without
         * Demonstrated in a claimed skill. Switch off once enough verifiers hold a level.
         */
        @WithDefault("true")
        boolean vettedOwnerException();

        /** ATTEST decisions per verifier and calendar quarter (LLD 23.3: under 30). */
        @WithDefault("30")
        int quota();

        /** Characters of scope a level 2 attestation needs (LLD 23.3 quality rule: 50). */
        @WithDefault("50")
        int minScopeLength();

        /**
         * Batches of candidates (a page and one more each) the attestation queue reads per request before it hands
         * out a cursor, so records the caller may not decide on cannot make one request slow.
         */
        @WithDefault("5")
        int queueScanBatches();
    }

    /** In-process caches; no defaults, so start-up fails when a setting is missing (LLD 13). */
    interface Cache {

        Local verifierEligibility();

        interface Local {

            Duration expireAfterWrite();

            long maximumSize();
        }
    }

    interface Integrity {

        Reciprocity reciprocity();

        interface Reciprocity {

            /** More than this many attestations between two people who attested each other are flagged (3). */
            @WithDefault("3")
            int limit();

            @WithDefault("P90D")
            Duration window();
        }
    }
}
