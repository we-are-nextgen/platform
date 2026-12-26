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
}
