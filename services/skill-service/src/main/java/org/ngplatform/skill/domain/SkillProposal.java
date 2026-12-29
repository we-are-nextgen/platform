package org.ngplatform.skill.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

/** A proposal in the taxonomy team's queue (LLD 23.4). Only OPEN proposals can be decided. */
public record SkillProposal(UUID id, UUID proposedBy, String name, UUID areaId, ProposalKind kind, UUID aliasOf,
                            String note, ProposalStatus status, UUID decidedBy, UUID mergedInto,
                            OffsetDateTime createdAt) {

    public boolean open() {
        return status == ProposalStatus.OPEN;
    }
}
