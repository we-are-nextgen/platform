package org.ngplatform.contribution.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.contribution.application.port.ContributionRepository;
import org.ngplatform.contribution.application.port.OrganisationDirectory;
import org.ngplatform.contribution.application.port.PeopleDirectory;
import org.ngplatform.contribution.application.port.ProjectDirectory;
import org.ngplatform.contribution.application.port.SkillCatalogue;
import org.ngplatform.contribution.application.port.SummaryCache;
import org.ngplatform.contribution.domain.ProjectMembership;
import org.ngplatform.contribution.domain.ProjectRole;
import org.ngplatform.contribution.domain.ProjectSnapshot;
import org.ngplatform.contribution.domain.ProjectState;

import org.ngplatform.platform.ids.Ids;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Keeps the read models of LLD 23.3 from other services' events, and applies RewardDelivered and PersonErased to
 * the records. Called inside the inbox's transaction, once per event.
 */
@ApplicationScoped
public class EventHandlers {

    private final ProjectDirectory projects;
    private final PeopleDirectory people;
    private final OrganisationDirectory organisations;
    private final ContributionRepository contributions;
    private final SummaryCache summaries;
    private final SkillCatalogue skills;

    @Inject
    public EventHandlers(ProjectDirectory projects, PeopleDirectory people, OrganisationDirectory organisations,
                         ContributionRepository contributions, SummaryCache summaries, SkillCatalogue skills) {
        this.skills = skills;
        this.projects = projects;
        this.people = people;
        this.organisations = organisations;
        this.contributions = contributions;
        this.summaries = summaries;
    }

    /** ProjectStateChanged: the project's current state and organisation. */
    public void projectStateChanged(UUID projectId, UUID organisationId, ProjectState to) {
        projects.saveProject(new ProjectSnapshot(projectId, organisationId, to));
    }

    /** ProjectMemberAdded: the owner at creation, others when their application is accepted. */
    public void memberAdded(UUID projectId, UUID personId, ProjectRole role) {
        projects.saveMembership(new ProjectMembership(projectId, personId, role, true));
    }

    /** ProjectMemberRemoved: the person keeps the role on record, inactive (history for attestations). */
    public void memberRemoved(UUID projectId, UUID personId) {
        projects.membership(projectId, personId).ifPresent(m ->
                projects.saveMembership(new ProjectMembership(projectId, personId, m.role(), false)));
    }

    // ---------- profile-service

    public void organisationChanged(UUID organisationId, String type, String status) {
        organisations.saveOrganisation(organisationId, type, status);
    }

    public void membershipChanged(UUID organisationId, UUID personId, String role, String status) {
        people.saveOrganisationMembership(organisationId, personId, role, status);
    }

    public void consentChanged(UUID personId, String type, boolean granted, OffsetDateTime changedAt) {
        people.saveConsent(personId, type, granted, changedAt);
    }

    /**
     * PersonErased (LLD 23.3: erasure anonymises). The records stay, because projects, verifiers and funders rely
     * on them, under a new random ID that is not kept anywhere, and without what the person wrote or linked.
     */
    public void personErased(UUID personId) {
        contributions.anonymise(personId, Ids.newId());
        people.forget(personId);
        summaries.evictAfterCommit(personId);
    }

    // ---------- skill-service

    public void skillLevelChanged(UUID personId, UUID skillId, String level) {
        people.saveSkillLevel(personId, skillId, level);
    }

    /** SkillPublished: the skill can be named on contributions (#46). */
    public void skillPublished(UUID skillId, int taxonomyVersion) {
        skills.published(skillId, taxonomyVersion);
    }

    /** SkillRetired: new contributions and new versions can no longer add the skill (#46). */
    public void skillRetired(UUID skillId, int taxonomyVersion) {
        skills.retired(skillId, taxonomyVersion);
    }

    // ---------- trust-safety-service

    public void sanctionApplied(UUID sanctionId, String subjectType, UUID subjectId, String type,
                                OffsetDateTime until) {
        people.saveSanction(sanctionId, subjectType, subjectId, type, true, until);
    }

    public void sanctionLifted(UUID sanctionId, String subjectType, UUID subjectId, String type) {
        people.saveSanction(sanctionId, subjectType, subjectId, type, false, null);
    }

    // ---------- reward-service

    public void rewardCommitted(UUID commitmentId, UUID projectId, UUID rewardOfferId, UUID funderOrganisationId) {
        organisations.saveFunding(commitmentId, projectId, rewardOfferId, funderOrganisationId, true);
    }

    public void rewardCommitmentWithdrawn(UUID commitmentId) {
        organisations.withdrawFunding(commitmentId);
    }

    /** RewardDelivered: the contribution can no longer be withdrawn. */
    public void rewardDelivered(UUID contributionId) {
        contributions.findById(contributionId).ifPresent(c -> {
            c.rewardDelivered();
            contributions.save(c);
        });
    }
}
