package org.ngplatform.sample.api;

import org.ngplatform.sample.application.CreateProject;

public class ProjectResource {
    private final CreateProject create = new CreateProject();

    public String post(String title) {
        return create.create(title).title();
    }
}
