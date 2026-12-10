package org.ngplatform.project.api;

import jakarta.enterprise.context.ApplicationScoped;
import org.ngplatform.project.api.generated.model.ApplicationPage;
import org.ngplatform.project.api.generated.model.ProjectMemberPage;
import org.ngplatform.project.api.generated.model.ProjectSummaryPage;
import org.ngplatform.project.application.Views;
import org.ngplatform.project.application.port.Page;
import org.ngplatform.project.domain.Application;
import org.ngplatform.project.domain.Milestone;
import org.ngplatform.project.domain.Project;
import org.ngplatform.project.domain.ProjectDraft;
import org.ngplatform.project.domain.ProjectMember;
import org.ngplatform.project.domain.RewardOffer;

import java.util.ArrayList;

/** Maps between the generated API models and the use cases' types (hand-written, as in profile-service). */
@ApplicationScoped
public class ApiMapper {

    // ---------- projects

    public ProjectDraft draft(org.ngplatform.project.api.generated.model.ProjectCreate c) {
        return new ProjectDraft(c.getTitle(), c.getSummary(), c.getDescription(), c.getDomainId(), c.getSkillIds(),
                c.getCapacity(), c.getPaymentTerms(), c.getStartsOn(), c.getEndsOn());
    }

    /**
     * PATCH body. The generated model starts list fields as empty lists, so an absent skillIds arrives as an
     * empty list: that means "unchanged" (a project cannot go to review without a skill anyway).
     */
    public ProjectDraft changes(org.ngplatform.project.api.generated.model.ProjectUpdate u) {
        var skills = u.getSkillIds() == null || u.getSkillIds().isEmpty() ? null : u.getSkillIds();
        return new ProjectDraft(u.getTitle(), u.getSummary(), u.getDescription(), u.getDomainId(), skills,
                u.getCapacity(), u.getPaymentTerms(), u.getStartsOn(), u.getEndsOn());
    }

    public org.ngplatform.project.api.generated.model.Project project(Views.ProjectView v) {
        Project p = v.project();
        var out = new org.ngplatform.project.api.generated.model.Project();
        out.setId(p.id());
        out.setOrganisationId(p.organisationId());
        out.setOwnerId(p.ownerId());
        out.setTitle(p.title());
        out.setSummary(p.summary());
        out.setDescription(p.description());
        out.setDomainId(p.domainId());
        out.setSkillIds(new ArrayList<>(p.skillIds()));
        out.setCapacity(p.capacity());
        out.setMemberCount(v.memberCount());
        out.setPaymentTerms(p.paymentTerms());
        out.setAgreementTemplateVersion(p.agreementTemplateVersion());
        out.setStartsOn(p.startsOn());
        out.setEndsOn(p.endsOn());
        out.setStatus(org.ngplatform.project.api.generated.model.ProjectStatus.fromString(p.status().name()));
        out.setPauseReason(p.pauseReason());
        out.setLastActivityAt(p.lastActivityAt());
        out.setMilestones(v.milestones().stream().map(this::milestone).toList());
        out.setRewardOffers(v.offers().stream().map(this::rewardOffer).toList());
        out.setCreatedAt(p.createdAt());
        out.setVersion(p.version());
        return out;
    }

    public org.ngplatform.project.api.generated.model.ProjectSummary summary(Views.ProjectSummaryView v) {
        var out = new org.ngplatform.project.api.generated.model.ProjectSummary();
        out.setId(v.id());
        out.setOrganisationId(v.organisationId());
        out.setOrganisationName(v.organisationName());
        out.setTitle(v.title());
        out.setSummary(v.summary());
        out.setDomainId(v.domainId());
        out.setSkillIds(new ArrayList<>(v.skillIds()));
        out.setCapacity(v.capacity());
        out.setMemberCount(v.memberCount());
        out.setStatus(org.ngplatform.project.api.generated.model.ProjectStatus.fromString(v.status().name()));
        out.setRewardTypes(v.rewardTypes().stream()
                .map(t -> org.ngplatform.project.api.generated.model.RewardType.fromString(t.name())).toList());
        return out;
    }

    public ProjectSummaryPage summaryPage(Views.SummaryPage page) {
        var out = new ProjectSummaryPage();
        out.setItems(page.items().stream().map(this::summary).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }

    // ---------- milestones and reward offers

    public org.ngplatform.project.api.generated.model.ProjectMilestone milestone(Milestone m) {
        var out = new org.ngplatform.project.api.generated.model.ProjectMilestone();
        out.setId(m.id());
        out.setPosition(m.position());
        out.setTitle(m.title());
        out.setDescription(m.description());
        out.setDueOn(m.dueOn());
        out.setWeight(m.weight());
        out.setStatus(org.ngplatform.project.api.generated.model.MilestoneStatus.fromString(m.status().name()));
        out.setSignedOffBy(m.signedOffBy());
        out.setSignedOffAt(m.signedOffAt());
        return out;
    }

    public org.ngplatform.project.domain.MilestoneStatus milestoneStatus(
            org.ngplatform.project.api.generated.model.MilestoneUpdate.StatusEnum status) {
        return status == null ? null : org.ngplatform.project.domain.MilestoneStatus.valueOf(status.name());
    }

    public org.ngplatform.project.api.generated.model.RewardOffer rewardOffer(RewardOffer o) {
        var out = new org.ngplatform.project.api.generated.model.RewardOffer();
        out.setId(o.id());
        out.setMilestoneId(o.milestoneId());
        out.setType(org.ngplatform.project.api.generated.model.RewardType.fromString(o.type().name()));
        out.setFunderOrganisationId(o.funderOrganisationId());
        out.setApproxValue(o.approxValue());
        out.setCurrency(o.currency());
        out.setQuantity(o.quantity());
        out.setStatus(org.ngplatform.project.api.generated.model.RewardOffer.StatusEnum.fromString(o.status().name()));
        return out;
    }

    public org.ngplatform.project.domain.RewardType rewardType(org.ngplatform.project.api.generated.model.RewardType t) {
        return org.ngplatform.project.domain.RewardType.valueOf(t.name());
    }

    // ---------- applications and members

    public org.ngplatform.project.api.generated.model.Application application(Application a) {
        var out = new org.ngplatform.project.api.generated.model.Application();
        out.setId(a.id());
        out.setProjectId(a.projectId());
        out.setPersonId(a.personId());
        out.setMotivation(a.motivation());
        out.setSkillIds(new ArrayList<>(a.skillIds()));
        out.setStatus(org.ngplatform.project.api.generated.model.ApplicationStatus.fromString(a.status().name()));
        out.setDecidedBy(a.decidedBy());
        out.setReason(a.reason());
        out.setCreatedAt(a.createdAt());
        out.setVersion(a.version());
        return out;
    }

    public ApplicationPage applicationPage(Page<Application> page) {
        var out = new ApplicationPage();
        out.setItems(page.items().stream().map(this::application).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }

    public org.ngplatform.project.domain.ApplicationStatus applicationStatus(
            org.ngplatform.project.api.generated.model.ApplicationStatus status) {
        return status == null ? null : org.ngplatform.project.domain.ApplicationStatus.valueOf(status.name());
    }

    public org.ngplatform.project.domain.ProjectStatus projectStatus(
            org.ngplatform.project.api.generated.model.ProjectStatus status) {
        return status == null ? null : org.ngplatform.project.domain.ProjectStatus.valueOf(status.name());
    }

    public org.ngplatform.project.api.generated.model.ProjectMember member(ProjectMember m) {
        var out = new org.ngplatform.project.api.generated.model.ProjectMember();
        out.setPersonId(m.personId());
        out.setRole(org.ngplatform.project.api.generated.model.ProjectMember.RoleEnum.fromString(m.role().name()));
        out.setJoinedAt(m.joinedAt());
        out.setLeftAt(m.leftAt());
        return out;
    }

    public ProjectMemberPage memberPage(Page<ProjectMember> page) {
        var out = new ProjectMemberPage();
        out.setItems(page.items().stream().map(this::member).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }
}
