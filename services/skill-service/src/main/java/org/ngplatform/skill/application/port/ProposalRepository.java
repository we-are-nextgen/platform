package org.ngplatform.skill.application.port;

import org.ngplatform.skill.domain.ProposalStatus;
import org.ngplatform.skill.domain.SkillProposal;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProposalRepository {

    void insert(SkillProposal proposal);

    /** Locks the row until the transaction ends, so two curators cannot decide the same proposal. */
    Optional<SkillProposal> findForUpdate(UUID id);

    void decide(UUID id, ProposalStatus status, UUID decidedBy, UUID mergedInto, String rejectReason,
                OffsetDateTime decidedAt);

    List<SkillProposal> list(ProposalStatus status, UUID after, int limit);
}
