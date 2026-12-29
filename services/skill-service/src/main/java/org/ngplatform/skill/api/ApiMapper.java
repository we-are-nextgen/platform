package org.ngplatform.skill.api;

import jakarta.enterprise.context.ApplicationScoped;
import org.ngplatform.skill.api.generated.model.JobRolePage;
import org.ngplatform.skill.api.generated.model.PersonSkill;
import org.ngplatform.skill.api.generated.model.PersonSkillList;
import org.ngplatform.skill.api.generated.model.ResolvedTerm;
import org.ngplatform.skill.api.generated.model.SkillAreaPage;
import org.ngplatform.skill.api.generated.model.SkillPage;
import org.ngplatform.skill.api.generated.model.SkillProposalPage;
import org.ngplatform.skill.api.generated.model.SkillResolveResult;
import org.ngplatform.skill.application.Views;
import org.ngplatform.skill.application.port.Page;
import org.ngplatform.skill.domain.JobRole;
import org.ngplatform.skill.domain.ProposalKind;
import org.ngplatform.skill.domain.Skill;
import org.ngplatform.skill.domain.SkillArea;
import org.ngplatform.skill.domain.SkillProposal;
import org.ngplatform.skill.domain.SkillType;

import java.net.URI;
import java.util.List;

/** Domain and views to the generated API models and back. */
@ApplicationScoped
public class ApiMapper {

    public org.ngplatform.skill.api.generated.model.Skill skill(Skill s) {
        var out = new org.ngplatform.skill.api.generated.model.Skill();
        out.setId(s.id());
        out.setCode(s.code());
        out.setAreaId(s.areaId());
        out.setType(org.ngplatform.skill.api.generated.model.SkillType.fromString(s.type().name()));
        out.setNames(s.names());
        out.setStatus(org.ngplatform.skill.api.generated.model.Skill.StatusEnum.fromString(s.status().name()));
        out.setTaxonomyVersion(s.taxonomyVersion());
        out.setEscoUri(s.escoUri() == null ? null : URI.create(s.escoUri()));
        out.setSfiaCode(s.sfiaCode());
        out.setAliases(s.aliases());
        return out;
    }

    public SkillPage skills(Page<Skill> page) {
        var out = new SkillPage();
        out.setItems(page.items().stream().map(this::skill).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }

    public org.ngplatform.skill.api.generated.model.SkillArea area(SkillArea a) {
        var out = new org.ngplatform.skill.api.generated.model.SkillArea();
        out.setId(a.id());
        out.setTrackId(a.trackId());
        out.setCode(a.code());
        out.setNames(a.names());
        return out;
    }

    public SkillAreaPage areas(Page<SkillArea> page) {
        var out = new SkillAreaPage();
        out.setItems(page.items().stream().map(this::area).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }

    public org.ngplatform.skill.api.generated.model.JobRole jobRole(JobRole r) {
        var out = new org.ngplatform.skill.api.generated.model.JobRole();
        out.setId(r.id());
        out.setCode(r.code());
        out.setTrackId(r.trackId());
        out.setNames(r.names());
        out.setSkillIds(r.skillIds());
        return out;
    }

    public JobRolePage jobRoles(Page<JobRole> page) {
        var out = new JobRolePage();
        out.setItems(page.items().stream().map(this::jobRole).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }

    public org.ngplatform.skill.api.generated.model.SkillProposal proposal(SkillProposal p) {
        var out = new org.ngplatform.skill.api.generated.model.SkillProposal();
        out.setId(p.id());
        out.setProposedBy(p.proposedBy());
        out.setName(p.name());
        out.setAreaId(p.areaId());
        out.setKind(org.ngplatform.skill.api.generated.model.ProposalKind.fromString(p.kind().name()));
        out.setAliasOf(p.aliasOf());
        out.setNote(p.note());
        out.setStatus(org.ngplatform.skill.api.generated.model.SkillProposal.StatusEnum
                .fromString(p.status().name()));
        out.setDecidedBy(p.decidedBy());
        out.setMergedInto(p.mergedInto());
        out.setCreatedAt(p.createdAt());
        return out;
    }

    public SkillProposalPage proposals(Page<SkillProposal> page) {
        var out = new SkillProposalPage();
        out.setItems(page.items().stream().map(this::proposal).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }

    public PersonSkillList personSkills(Views.PersonSkills skills) {
        var out = new PersonSkillList();
        out.setPersonId(skills.personId());
        out.setSkills(skills.skills().stream().map(s -> {
            var p = new PersonSkill();
            p.setSkillId(s.skillId());
            p.setCode(s.code());
            p.setNames(s.names());
            p.setLevel(org.ngplatform.skill.api.generated.model.SkillLevel.fromString(s.level().name()));
            p.setDeclared(s.declared());
            p.setVerifiedCount(s.verifiedCount());
            p.setDistinctVerifiers(s.distinctVerifiers());
            p.setDated(s.dated());
            p.setLastEvidenceAt(s.lastEvidenceAt());
            return p;
        }).toList());
        return out;
    }

    public SkillResolveResult resolved(List<Views.ResolvedTerm> terms) {
        var out = new SkillResolveResult();
        out.setResults(terms.stream().map(t -> {
            var r = new ResolvedTerm();
            r.setTerm(t.term());
            r.setSkillId(t.skillId());
            r.setCode(t.code());
            return r;
        }).toList());
        return out;
    }

    public SkillType type(org.ngplatform.skill.api.generated.model.SkillType t) {
        return t == null ? null : SkillType.valueOf(t.value());
    }

    public ProposalKind kind(org.ngplatform.skill.api.generated.model.ProposalKind k) {
        return ProposalKind.valueOf(k.value());
    }

    public static String uri(URI uri) {
        return uri == null ? null : uri.toString();
    }
}
