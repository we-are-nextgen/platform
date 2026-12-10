package org.ngplatform.project.application;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.time.Duration;

/** project-service limits and periods (LLD 23.2; defaults accepted with D40). */
@ConfigMapping(prefix = "project")
public interface ProjectConfig {

    /** Inactivity warning after this long without activity. */
    @WithDefault("P45D")
    Duration inactivityWarning();

    /** Abandonment after this long without activity (and after the warning). */
    @WithDefault("P60D")
    Duration inactivityAbandon();

    /** Projects handled per inactivity-job run. */
    @WithDefault("200")
    int inactivityBatch();
}
