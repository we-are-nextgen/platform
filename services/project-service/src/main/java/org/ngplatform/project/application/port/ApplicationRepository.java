package org.ngplatform.project.application.port;

import org.ngplatform.project.domain.Application;
import org.ngplatform.project.domain.ApplicationStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApplicationRepository {

    Optional<Application> find(UUID projectId, UUID applicationId);

    boolean hasOpen(UUID projectId, UUID personId);

    List<Application> listByProject(UUID projectId, ApplicationStatus status, UUID after, int max);

    List<Application> listByPerson(UUID personId, ApplicationStatus status, UUID after, int max);

    /** Every application of a person, for erasure. */
    List<Application> allByPerson(UUID personId);

    void save(Application application);
}
