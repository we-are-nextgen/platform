package org.ngplatform.sample.infrastructure;

import org.ngplatform.sample.domain.Project;

public class ProjectRepository {
    public Project load() {
        return new Project("stored");
    }
}
