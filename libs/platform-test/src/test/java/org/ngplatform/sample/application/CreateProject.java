package org.ngplatform.sample.application;

import org.ngplatform.sample.domain.Project;

public class CreateProject {
    public Project create(String title) {
        return new Project(title);
    }
}
