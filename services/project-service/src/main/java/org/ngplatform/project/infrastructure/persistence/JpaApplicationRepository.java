package org.ngplatform.project.infrastructure.persistence;

import io.quarkus.panache.common.Parameters;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.platform.errors.PlatformException;
import org.ngplatform.platform.errors.SharedErrorCodes;
import org.ngplatform.project.application.port.ApplicationRepository;
import org.ngplatform.project.domain.Application;
import org.ngplatform.project.domain.ApplicationStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class JpaApplicationRepository implements ApplicationRepository {

    private final ApplicationEntities store;

    @Inject
    public JpaApplicationRepository(ApplicationEntities store) {
        this.store = store;
    }

    @Override
    public Optional<Application> find(UUID projectId, UUID applicationId) {
        return store.findByIdOptional(applicationId).filter(e -> e.projectId.equals(projectId))
                .map(JpaApplicationRepository::toDomain);
    }

    @Override
    public boolean hasOpen(UUID projectId, UUID personId) {
        return store.count("projectId = ?1 and personId = ?2 and status = ?3", projectId, personId,
                ApplicationStatus.SUBMITTED) > 0;
    }

    @Override
    public List<Application> listByProject(UUID projectId, ApplicationStatus status, UUID after, int max) {
        return list("projectId = :owner", Parameters.with("owner", projectId), status, after, max);
    }

    @Override
    public List<Application> listByPerson(UUID personId, ApplicationStatus status, UUID after, int max) {
        return list("personId = :owner", Parameters.with("owner", personId), status, after, max);
    }

    @Override
    public List<Application> allByPerson(UUID personId) {
        return store.list("personId", personId).stream().map(JpaApplicationRepository::toDomain).toList();
    }

    private List<Application> list(String where, Parameters params, ApplicationStatus status, UUID after, int max) {
        String q = where + " and id > :after" + (status == null ? "" : " and status = :status") + " order by id";
        params.and("after", after == null ? JpaProjectRepository.MIN : after);
        if (status != null) {
            params.and("status", status);
        }
        return store.find(q, params).page(0, max).list().stream().map(JpaApplicationRepository::toDomain).toList();
    }

    @Override
    public void save(Application a) {
        ApplicationEntity e = store.findByIdOptional(a.id()).orElse(null);
        if (e == null) {
            e = new ApplicationEntity();
            e.id = a.id();
            e.projectId = a.projectId();
            e.personId = a.personId();
            e.skillIds.addAll(a.skillIds());
            e.createdAt = a.createdAt();
            copy(a, e);
            store.persist(e);
        } else {
            if (e.version != a.version()) {
                throw new PlatformException(SharedErrorCodes.PRECONDITION_FAILED, 412,
                        "The application changed meanwhile");
            }
            copy(a, e);
        }
        store.flush();
        a.versionIs(e.version);
    }

    private static void copy(Application a, ApplicationEntity e) {
        e.motivation = a.motivation();
        e.status = a.status();
        e.decidedBy = a.decidedBy();
        e.reason = a.reason();
        e.decidedAt = a.decidedAt();
        e.remindedAt = a.remindedAt();
    }

    private static Application toDomain(ApplicationEntity e) {
        return new Application(e.id, e.projectId, e.personId, e.motivation, new ArrayList<>(e.skillIds), e.status,
                e.decidedBy, e.reason, e.createdAt, e.decidedAt, e.remindedAt, e.version);
    }
}
