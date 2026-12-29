package org.ngplatform.skill.application;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import org.ngplatform.skill.domain.LevelRules;

import java.time.Period;

/** skill-service limits and thresholds (LLD 23.4; defaults accepted with D40). */
@ConfigMapping(prefix = "skill")
public interface SkillConfig {

    /** Declared skills per person (LLD 23.4: more than 30 answers TOO_MANY_DECLARED_SKILLS). */
    @WithDefault("30")
    int maxDeclared();

    Levels levels();

    Jobs jobs();

    interface Jobs {

        Dated dated();

        /** Marks levels with no new evidence for levels.dated-after as dated. */
        interface Dated {

            /** When the job runs (read by the scheduler as ${skill.jobs.dated.cron}). */
            @WithDefault("0 30 3 * * ?")
            String cron();

            /** Levels per transaction. */
            @WithDefault("500")
            int batch();
        }
    }

    interface Levels {

        /** Demonstrated: attested contributions at level 2 or higher with the skill. */
        @WithDefault("1")
        int demonstratedMin();

        /** Established: this many contributions ... */
        @WithDefault("3")
        int establishedMin();

        /** ... from this many distinct verifiers ... */
        @WithDefault("2")
        int establishedVerifiers();

        /** ... or this many at level 3. */
        @WithDefault("1")
        int establishedLevel3();

        /** Recognised: evidence spread over at least this period ... */
        @WithDefault("P12M")
        Period recognisedSpan();

        /** ... and this many REVIEW or TEACHING_MENTORING contributions. */
        @WithDefault("2")
        int recognisedMentoring();

        /** Dated: no new evidence for this period. */
        @WithDefault("P24M")
        Period datedAfter();
    }

    default LevelRules rules() {
        Levels l = levels();
        return new LevelRules(l.demonstratedMin(), l.establishedMin(), l.establishedVerifiers(), l.establishedLevel3(),
                l.recognisedSpan(), l.recognisedMentoring(), l.datedAfter());
    }
}
