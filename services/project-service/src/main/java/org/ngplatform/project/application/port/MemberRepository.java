package org.ngplatform.project.application.port;

import org.ngplatform.project.domain.ProjectMember;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface MemberRepository {

    Optional<ProjectMember> findActive(UUID projectId, UUID personId);

    int countActive(UUID projectId);

    /** Active member counts for several projects (summaries). */
    Map<UUID, Integer> countActive(Collection<UUID> projectIds);

    /** Current and former members, ordered by ID. */
    List<ProjectMember> list(UUID projectId, UUID after, int max);

    /** A person's current memberships, for erasure. */
    List<ProjectMember> activeByPerson(UUID personId);

    void save(ProjectMember member);
}
