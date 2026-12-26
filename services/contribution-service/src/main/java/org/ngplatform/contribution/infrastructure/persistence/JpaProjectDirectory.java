package org.ngplatform.contribution.infrastructure.persistence;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.contribution.application.port.ProjectDirectory;
import org.ngplatform.contribution.domain.ProjectMembership;
import org.ngplatform.contribution.domain.ProjectSnapshot;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class JpaProjectDirectory implements ProjectDirectory {

    private final ProjectRefEntities projects;
    private final ProjectMemberRefEntities members;
    private final Clock clock;

    @Inject
    public JpaProjectDirectory(ProjectRefEntities projects, ProjectMemberRefEntities members, Clock clock) {
        this.projects = projects;
        this.members = members;
        this.clock = clock;
    }

    @Override
    public Optional<ProjectSnapshot> project(UUID projectId) {
        return projects.findByIdOptional(projectId)
                .map(e -> new ProjectSnapshot(e.projectId, e.organisationId, e.state));
    }

    @Override
    public void saveProject(ProjectSnapshot p) {
        ProjectRefEntity e = projects.findByIdOptional(p.projectId()).orElse(null);
        boolean added = e == null;
        if (added) {
            e = new ProjectRefEntity();
            e.projectId = p.projectId();
        }
        e.organisationId = p.organisationId() != null ? p.organisationId() : e.organisationId;
        e.state = p.state();
        e.updatedAt = OffsetDateTime.now(clock);
        if (added) {
            projects.persist(e);
        }
    }

    @Override
    public Optional<ProjectMembership> membership(UUID projectId, UUID personId) {
        return members.findByIdOptional(new ProjectMemberRefEntity.Key(projectId, personId))
                .map(e -> new ProjectMembership(projectId, personId, e.role, e.active));
    }

    @Override
    public void saveMembership(ProjectMembership m) {
        var key = new ProjectMemberRefEntity.Key(m.projectId(), m.personId());
        ProjectMemberRefEntity e = members.findByIdOptional(key).orElse(null);
        boolean added = e == null;
        if (added) {
            e = new ProjectMemberRefEntity();
            e.key = key;
        }
        e.role = m.role();
        e.active = m.active();
        e.updatedAt = OffsetDateTime.now(clock);
        if (added) {
            members.persist(e);
        }
    }

    @Override
    public int activeMembers(UUID projectId) {
        return (int) members.count("key.projectId = ?1 and active = true", projectId);
    }
}
