package org.ngplatform.skill.api;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.skill.api.generated.model.ProposalAccept;
import org.ngplatform.skill.api.generated.model.ProposalCreate;
import org.ngplatform.skill.api.generated.model.ProposalMerge;
import org.ngplatform.skill.api.generated.model.ProposalReject;
import org.ngplatform.skill.api.generated.model.Skill;
import org.ngplatform.skill.api.generated.model.SkillProposal;
import org.ngplatform.skill.api.generated.model.SkillProposalPage;
import org.ngplatform.skill.api.generated.resources.SkillProposalsResource;
import org.ngplatform.skill.application.ProposalService;
import org.ngplatform.skill.domain.ProposalStatus;

import java.net.URI;
import java.util.UUID;

/** /api/v1/skill-proposals/**: contributors propose, taxonomy curators decide (LLD 23.4). */
public class SkillProposalsResourceImpl implements SkillProposalsResource {

    @Inject
    ProposalService proposals;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;
    @Inject
    ResponseMeta meta;

    @Override
    @RolesAllowed(Roles.CONTRIBUTOR)
    public SkillProposal proposeSkill(ProposalCreate c, String acceptLanguage) {
        var p = proposals.propose(callers.required(), c.getName(), mapper.kind(c.getKind()), c.getAreaId(),
                c.getAliasOf(), c.getNote());
        meta.created(URI.create("/api/v1/skill-proposals/" + p.id()));
        return mapper.proposal(p);
    }

    @Override
    @RolesAllowed(Roles.TAXONOMY_CURATOR)
    public SkillProposalPage listSkillProposals(String status, String cursor, Integer limit, String acceptLanguage) {
        return mapper.proposals(proposals.list(status == null ? null : ProposalStatus.valueOf(status), cursor, limit));
    }

    @Override
    @RolesAllowed(Roles.TAXONOMY_CURATOR)
    public Skill acceptSkillProposal(UUID proposalId, ProposalAccept a, String acceptLanguage) {
        return mapper.skill(proposals.accept(callers.required(), proposalId, a.getCode(), mapper.type(a.getType()),
                a.getNames(), a.getAreaId()));
    }

    @Override
    @RolesAllowed(Roles.TAXONOMY_CURATOR)
    public Skill mergeSkillProposal(UUID proposalId, ProposalMerge m, String acceptLanguage) {
        return mapper.skill(proposals.merge(callers.required(), proposalId, m.getSkillId()));
    }

    @Override
    @RolesAllowed(Roles.TAXONOMY_CURATOR)
    public SkillProposal rejectSkillProposal(UUID proposalId, ProposalReject r, String acceptLanguage) {
        return mapper.proposal(proposals.reject(callers.required(), proposalId, r.getReason()));
    }
}
