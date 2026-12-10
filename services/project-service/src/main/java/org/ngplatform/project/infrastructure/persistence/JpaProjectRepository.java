package org.ngplatform.project.infrastructure.persistence;

import io.quarkus.panache.common.Parameters;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.platform.errors.PlatformException;
import org.ngplatform.platform.errors.SharedErrorCodes;
import org.ngplatform.project.application.port.ProjectRepository;
import org.ngplatform.project.domain.Project;
import org.ngplatform.project.domain.ProjectStatus;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@ApplicationScoped
public class JpaProjectRepository implements ProjectRepository {

    static final UUID MIN = new UUID(0, 0);

    private final ProjectEntities store;
    private final Clock clock;

    @Inject
    public JpaProjectRepository(ProjectEntities store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    @Override
    public Optional<Project> findById(UUID id) {
        return store.findByIdOptional(id).map(JpaProjectRepository::toDomain);
    }

    @Override
    public void save(Project p) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        ProjectEntity e = store.findByIdOptional(p.id()).orElse(null);
        if (e == null) {
            e = new ProjectEntity();
            e.id = p.id();
            e.organisationId = p.organisationId();
            e.ownerId = p.ownerId();
            e.createdAt = p.createdAt();
            copy(p, e, now);
            store.persist(e);
        } else {
            if (e.version != p.version()) {
                throw new PlatformException(SharedErrorCodes.PRECONDITION_FAILED, 412, "The project changed meanwhile");
            }
            copy(p, e, now);
        }
        store.flush();
        p.versionIs(e.version);
    }

    @Override
    public List<Project> search(String text, UUID domainId, List<UUID> skillIds, Set<ProjectStatus> statuses,
                                UUID after, int max) {
        StringBuilder q = new StringBuilder("from ProjectEntity p where p.status in :statuses and p.id > :after");
        Parameters params = Parameters.with("statuses", statuses).and("after", after == null ? MIN : after);
        if (domainId != null) {
            q.append(" and p.domainId = :domain");
            params.and("domain", domainId);
        }
        if (skillIds != null) {
            q.append(" and exists (select 1 from ProjectEntity p2 join p2.skillIds s where p2 = p and s in :skills)");
            params.and("skills", skillIds);
        }
        if (text != null) {
            q.append(" and (lower(p.title) like :text escape '\\' or lower(p.summary) like :text escape '\\')");
            params.and("text", "%" + escape(text.toLowerCase(Locale.ROOT)) + "%");
        }
        q.append(" order by p.id");
        return store.find(q.toString(), params).page(0, max).list().stream()
                .map(JpaProjectRepository::toDomain).toList();
    }

    @Override
    public List<Project> listForMember(UUID personId, ProjectStatus status, UUID after, int max) {
        String q = """
                id in (select m.projectId from ProjectMemberEntity m where m.personId = :person and m.leftAt is null)
                and id > :after""" + (status == null ? "" : " and status = :status") + " order by id";
        Parameters params = Parameters.with("person", personId).and("after", after == null ? MIN : after);
        if (status != null) {
            params.and("status", status);
        }
        return store.find(q, params).page(0, max).list().stream().map(JpaProjectRepository::toDomain).toList();
    }

    @Override
    public List<Project> listQuietSince(Set<ProjectStatus> statuses, OffsetDateTime cutOff, int max) {
        return store.find("status in ?1 and lastActivityAt <= ?2 order by lastActivityAt", statuses, cutOff)
                .page(0, max).list().stream().map(JpaProjectRepository::toDomain).toList();
    }

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static void copy(Project p, ProjectEntity e, OffsetDateTime now) {
        e.title = p.title();
        e.summary = p.summary();
        e.description = p.description();
        e.domainId = p.domainId();
        e.skillIds.clear();
        e.skillIds.addAll(p.skillIds());
        e.capacity = p.capacity();
        e.paymentTerms = p.paymentTerms();
        e.agreementTemplateVersion = p.agreementTemplateVersion();
        e.startsOn = p.startsOn();
        e.endsOn = p.endsOn();
        e.status = p.status();
        e.pausedFrom = p.pausedFrom();
        e.pauseReason = p.pauseReason();
        e.suspended = p.suspended();
        e.lastActivityAt = p.lastActivityAt();
        e.inactivityWarnedAt = p.inactivityWarnedAt();
        e.updatedAt = now;
    }

    static Project toDomain(ProjectEntity e) {
        return new Project(e.id, e.organisationId, e.ownerId, e.title, e.summary, e.description, e.domainId,
                new ArrayList<>(e.skillIds), e.capacity, e.paymentTerms, e.agreementTemplateVersion, e.startsOn,
                e.endsOn, e.status, e.pausedFrom, e.pauseReason, e.suspended, e.lastActivityAt,
                e.inactivityWarnedAt, e.createdAt, e.version);
    }
}
