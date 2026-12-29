package org.ngplatform.skill.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.skill.application.port.Caller;
import org.ngplatform.skill.application.port.Cursors;
import org.ngplatform.skill.application.port.Page;
import org.ngplatform.skill.application.port.ProposalRepository;
import org.ngplatform.skill.application.port.TaxonomyRepository;
import org.ngplatform.skill.domain.ProposalKind;
import org.ngplatform.skill.domain.ProposalStatus;
import org.ngplatform.skill.domain.Skill;
import org.ngplatform.skill.domain.SkillErrors;
import org.ngplatform.skill.domain.SkillProposal;
import org.ngplatform.skill.domain.SkillType;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The proposal queue for the taxonomy team (LLD 23.4): contributors propose a new skill or an alias; curators accept
 * (a new skill), merge (the name becomes an alias of an existing skill) or reject. Only OPEN proposals are decided.
 */
@ApplicationScoped
public class ProposalService {

    private final ProposalRepository proposals;
    private final TaxonomyRepository taxonomy;
    private final TaxonomyService taxonomyService;
    private final Clock clock;

    @Inject
    public ProposalService(ProposalRepository proposals, TaxonomyRepository taxonomy, TaxonomyService taxonomyService,
                           Clock clock) {
        this.proposals = proposals;
        this.taxonomy = taxonomy;
        this.taxonomyService = taxonomyService;
        this.clock = clock;
    }

    @Transactional
    public SkillProposal propose(Caller caller, String name, ProposalKind kind, UUID areaId, UUID aliasOf,
                                 String note) {
        UUID by = caller.personId();
        String n = name.strip();
        if (kind == ProposalKind.ALIAS) {
            if (aliasOf == null) {
                throw Validation.invalid("aliasOf", "REQUIRED", "An alias proposal names the skill it is an alias of");
            }
            if (taxonomy.findSkill(aliasOf).isEmpty()) {
                throw TaxonomyService.skillNotFound(aliasOf);
            }
        }
        if (areaId != null) {
            taxonomyService.requireArea("areaId", areaId);
        }
        taxonomyService.requireFree(n, null);
        SkillProposal p = new SkillProposal(Ids.newId(), by, n, areaId, kind,
                kind == ProposalKind.ALIAS ? aliasOf : null, note == null || note.isBlank() ? null : note.strip(),
                ProposalStatus.OPEN, null, null, OffsetDateTime.now(clock));
        proposals.insert(p);
        return p;
    }

    @Transactional
    public Page<SkillProposal> list(ProposalStatus status, String cursor, Integer limit) {
        int n = Cursors.limit(limit);
        return Cursors.page(proposals.list(status, Cursors.decode(cursor), n), n, SkillProposal::id);
    }

    /** A new skill from the proposal, with the code, type, names and area the curator chose. */
    @Transactional
    public Skill accept(Caller caller, UUID id, String code, SkillType type, Map<String, String> names, UUID areaId) {
        UUID curator = caller.personId();
        open(id);
        Skill skill = taxonomyService.createSkill(code, areaId, type, names, null, null, List.of());
        proposals.decide(id, ProposalStatus.ACCEPTED, curator, skill.id(), null, OffsetDateTime.now(clock));
        return skill;
    }

    /** The proposed name becomes an alias of an existing skill. */
    @Transactional
    public Skill merge(Caller caller, UUID id, UUID skillId) {
        UUID curator = caller.personId();
        SkillProposal p = open(id);
        Skill skill = taxonomyService.addAlias(skillId, p.name());
        proposals.decide(id, ProposalStatus.MERGED, curator, skillId, null, OffsetDateTime.now(clock));
        return skill;
    }

    @Transactional
    public SkillProposal reject(Caller caller, UUID id, String reason) {
        UUID curator = caller.personId();
        SkillProposal p = open(id);
        proposals.decide(id, ProposalStatus.REJECTED, curator, null, reason.strip(), OffsetDateTime.now(clock));
        return new SkillProposal(p.id(), p.proposedBy(), p.name(), p.areaId(), p.kind(), p.aliasOf(), p.note(),
                ProposalStatus.REJECTED, curator, null, p.createdAt());
    }

    private SkillProposal open(UUID id) {
        SkillProposal p = proposals.findForUpdate(id).orElseThrow(() ->
                Errors.notFound(SkillErrors.PROPOSAL_NOT_FOUND, "No skill proposal %s".formatted(id)));
        if (!p.open()) {
            throw Errors.conflict(SkillErrors.INVALID_PROPOSAL_STATE,
                    "The proposal is already %s".formatted(p.status()));
        }
        return p;
    }
}
