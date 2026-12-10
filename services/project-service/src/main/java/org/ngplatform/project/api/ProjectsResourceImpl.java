package org.ngplatform.project.api;

import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.project.api.generated.model.AbandonRequest;
import org.ngplatform.project.api.generated.model.Application;
import org.ngplatform.project.api.generated.model.ApplicationCreate;
import org.ngplatform.project.api.generated.model.ApplicationDecision;
import org.ngplatform.project.api.generated.model.ApplicationPage;
import org.ngplatform.project.api.generated.model.ApplicationStatus;
import org.ngplatform.project.api.generated.model.MilestoneCreate;
import org.ngplatform.project.api.generated.model.MilestoneUpdate;
import org.ngplatform.project.api.generated.model.PauseRequest;
import org.ngplatform.project.api.generated.model.Project;
import org.ngplatform.project.api.generated.model.ProjectCreate;
import org.ngplatform.project.api.generated.model.ProjectMemberPage;
import org.ngplatform.project.api.generated.model.ProjectMilestone;
import org.ngplatform.project.api.generated.model.ProjectSummaryPage;
import org.ngplatform.project.api.generated.model.ProjectUpdate;
import org.ngplatform.project.api.generated.model.ReturnRequest;
import org.ngplatform.project.api.generated.model.RewardOffer;
import org.ngplatform.project.api.generated.model.RewardOfferCreate;
import org.ngplatform.project.api.generated.resources.ProjectsResource;
import org.ngplatform.project.application.ApplicationService;
import org.ngplatform.project.application.LifecycleService;
import org.ngplatform.project.application.MemberService;
import org.ngplatform.project.application.MilestoneService;
import org.ngplatform.project.application.ProjectQueries;
import org.ngplatform.project.application.ProjectService;
import org.ngplatform.project.application.RewardOfferService;
import org.ngplatform.project.application.Views;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * /api/v1/projects/**. Realm roles are checked here; project and organisation roles in the use cases
 * (x-protection levels of contracts/openapi.yaml, LLD 5 and 23.2).
 */
public class ProjectsResourceImpl implements ProjectsResource {

    @Inject
    ProjectService projects;
    @Inject
    ProjectQueries queries;
    @Inject
    LifecycleService lifecycle;
    @Inject
    MilestoneService milestones;
    @Inject
    RewardOfferService offers;
    @Inject
    ApplicationService applications;
    @Inject
    MemberService members;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;
    @Inject
    ResponseMeta meta;

    // ---------- projects

    /** x-protection: public. */
    @Override
    @PermitAll
    public ProjectSummaryPage searchProjects(String q, UUID domainId, List<UUID> skillId, String status,
                                             String cursor, Integer limit, String acceptLanguage) {
        return mapper.summaryPage(queries.search(q, domainId, skillId, status, cursor, limit));
    }

    /** x-protection: org-role OWNER or MEMBER (checked in the use case). */
    @Override
    @Authenticated
    public Project createProject(UUID idempotencyKey, ProjectCreate projectCreate, String acceptLanguage) {
        Views.ProjectView view = projects.create(callers.required(), idempotencyKey, projectCreate.getOrganisationId(),
                mapper.draft(projectCreate));
        meta.created(URI.create("/api/v1/projects/" + view.project().id())).etag(view.project().version());
        return mapper.project(view);
    }

    /** x-protection: public when OPEN or later; members and staff always. */
    @Override
    @PermitAll
    public Project getProject(UUID projectId, String acceptLanguage) {
        return withEtag(projects.get(projectId, callers.optional()));
    }

    @Override
    @Authenticated
    public Project updateProject(UUID projectId, String ifMatch, ProjectUpdate projectUpdate, String acceptLanguage) {
        return withEtag(projects.update(projectId, callers.required(), ifMatch, mapper.changes(projectUpdate)));
    }

    // ---------- state machine

    @Override
    @Authenticated
    public Project submitProject(UUID projectId, String acceptLanguage) {
        return withEtag(lifecycle.submit(projectId, callers.required()));
    }

    /** x-protection: staff moderator. */
    @Override
    @RolesAllowed(Roles.MODERATOR)
    public Project returnProject(UUID projectId, ReturnRequest returnRequest, String acceptLanguage) {
        return withEtag(lifecycle.returnToOwner(projectId, callers.required(), returnRequest.getReasons()));
    }

    /** x-protection: staff moderator. */
    @Override
    @RolesAllowed(Roles.MODERATOR)
    public Project openProject(UUID projectId, String acceptLanguage) {
        return withEtag(lifecycle.open(projectId, callers.required()));
    }

    @Override
    @Authenticated
    public Project startProject(UUID projectId, String acceptLanguage) {
        return withEtag(lifecycle.start(projectId, callers.required()));
    }

    @Override
    @Authenticated
    public Project pauseProject(UUID projectId, PauseRequest pauseRequest, String acceptLanguage) {
        return withEtag(lifecycle.pause(projectId, callers.required(), pauseRequest.getReason()));
    }

    @Override
    @Authenticated
    public Project resumeProject(UUID projectId, String acceptLanguage) {
        return withEtag(lifecycle.resume(projectId, callers.required()));
    }

    @Override
    @Authenticated
    public Project completeProject(UUID projectId, String acceptLanguage) {
        return withEtag(lifecycle.complete(projectId, callers.required()));
    }

    @Override
    @Authenticated
    public Project abandonProject(UUID projectId, AbandonRequest abandonRequest, String acceptLanguage) {
        return withEtag(lifecycle.abandon(projectId, callers.required(),
                abandonRequest == null ? null : abandonRequest.getReason()));
    }

    // ---------- milestones and reward offers

    @Override
    @Authenticated
    public ProjectMilestone createMilestone(UUID projectId, MilestoneCreate c, String acceptLanguage) {
        var m = milestones.create(projectId, callers.required(), c.getTitle(), c.getDescription(), c.getDueOn(),
                c.getWeight(), c.getPosition());
        meta.created(URI.create("/api/v1/projects/" + projectId + "/milestones/" + m.id()));
        return mapper.milestone(m);
    }

    @Override
    @Authenticated
    public ProjectMilestone updateMilestone(UUID projectId, UUID milestoneId, MilestoneUpdate u,
                                            String acceptLanguage) {
        return mapper.milestone(milestones.update(projectId, milestoneId, callers.required(), u.getTitle(),
                u.getDescription(), u.getDueOn(), u.getWeight(), u.getPosition(), mapper.milestoneStatus(u.getStatus())));
    }

    @Override
    @Authenticated
    public ProjectMilestone signOffMilestone(UUID projectId, UUID milestoneId, String acceptLanguage) {
        return mapper.milestone(milestones.signOff(projectId, milestoneId, callers.required()));
    }

    @Override
    @Authenticated
    public RewardOffer createRewardOffer(UUID projectId, RewardOfferCreate c, String acceptLanguage) {
        var offer = offers.create(projectId, callers.required(), c.getMilestoneId(), mapper.rewardType(c.getType()),
                c.getFunderOrganisationId(), c.getApproxValue(), c.getCurrency(), c.getQuantity());
        meta.created(URI.create("/api/v1/projects/" + projectId + "/reward-offers/" + offer.id()));
        return mapper.rewardOffer(offer);
    }

    @Override
    @Authenticated
    public Response deleteRewardOffer(UUID projectId, UUID offerId, String acceptLanguage) {
        offers.delete(projectId, offerId, callers.required());
        return Response.noContent().build();
    }

    // ---------- applications and members

    /** x-protection: contributor. */
    @Override
    @RolesAllowed(Roles.CONTRIBUTOR)
    public Application applyToProject(UUID projectId, UUID idempotencyKey, ApplicationCreate c,
                                      String acceptLanguage) {
        var application = applications.apply(projectId, callers.required(), idempotencyKey, c.getMotivation(),
                c.getSkillIds());
        meta.created(URI.create("/api/v1/projects/" + projectId + "/applications/" + application.id()));
        return mapper.application(application);
    }

    @Override
    @Authenticated
    public ApplicationPage listApplications(UUID projectId, ApplicationStatus status, String cursor, Integer limit,
                                            String acceptLanguage) {
        return mapper.applicationPage(applications.list(projectId, callers.required(),
                mapper.applicationStatus(status), cursor, limit));
    }

    @Override
    @Authenticated
    public Application acceptApplication(UUID projectId, UUID applicationId, ApplicationDecision d,
                                         String acceptLanguage) {
        return mapper.application(applications.accept(projectId, applicationId, callers.required(),
                d == null ? null : d.getReason()));
    }

    @Override
    @Authenticated
    public Application declineApplication(UUID projectId, UUID applicationId, ApplicationDecision d,
                                          String acceptLanguage) {
        return mapper.application(applications.decline(projectId, applicationId, callers.required(),
                d == null ? null : d.getReason()));
    }

    /** x-protection: contributor, own application only. */
    @Override
    @RolesAllowed(Roles.CONTRIBUTOR)
    public Application withdrawApplication(UUID projectId, UUID applicationId, String acceptLanguage) {
        return mapper.application(applications.withdraw(projectId, applicationId, callers.required()));
    }

    @Override
    @Authenticated
    public ProjectMemberPage listMembers(UUID projectId, String cursor, Integer limit, String acceptLanguage) {
        return mapper.memberPage(members.list(projectId, callers.required(), cursor, limit));
    }

    @Override
    @Authenticated
    public Response removeMember(UUID projectId, UUID personId, String acceptLanguage) {
        members.remove(projectId, personId, callers.required());
        return Response.noContent().build();
    }

    private Project withEtag(Views.ProjectView view) {
        meta.etag(view.project().version());
        return mapper.project(view);
    }
}
