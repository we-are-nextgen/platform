package org.ngplatform.contribution.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.contribution.application.Views.ContributionView;
import org.ngplatform.contribution.application.events.ContributionEvents;
import org.ngplatform.contribution.application.events.ContributionEvents.EvidenceRef;
import org.ngplatform.contribution.application.port.Caller;
import org.ngplatform.contribution.application.port.ContributionRepository;
import org.ngplatform.contribution.application.port.IdempotencyStore;
import org.ngplatform.contribution.application.port.ProjectDirectory;
import org.ngplatform.contribution.application.port.SkillCatalogue;
import org.ngplatform.contribution.application.port.SummaryCache;
import org.ngplatform.contribution.domain.Contribution;
import org.ngplatform.contribution.domain.ContributionErrors;
import org.ngplatform.contribution.domain.ContributionType;
import org.ngplatform.contribution.domain.ContributionVersion;
import org.ngplatform.contribution.domain.Evidence;
import org.ngplatform.contribution.domain.EvidenceDraft;
import org.ngplatform.contribution.domain.ProjectMembership;
import org.ngplatform.contribution.domain.VersionDraft;
import org.ngplatform.contribution.domain.Visibility;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.platform.rest.ETags;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Submitting and changing contributions: the contributor's side of LLD 23.3. */
@ApplicationScoped
public class ContributionService {

    static final String SUBMIT_OPERATION = "submitContribution";

    private final ContributionRepository contributions;
    private final ProjectDirectory projects;
    private final IdempotencyStore idempotency;
    private final ContributionAccess access;
    private final ContributionViews views;
    private final SummaryCache summaries;
    private final ContributionConfig config;
    private final Outbox outbox;
    private final Clock clock;
    private final SkillCatalogue skills;

    @Inject
    public ContributionService(ContributionRepository contributions, ProjectDirectory projects,
                               IdempotencyStore idempotency, ContributionAccess access, ContributionViews views,
                               SummaryCache summaries, ContributionConfig config,
                               @PlatformModule("contribution") Outbox outbox, Clock clock, SkillCatalogue skills) {
        this.skills = skills;
        this.contributions = contributions;
        this.projects = projects;
        this.idempotency = idempotency;
        this.access = access;
        this.views = views;
        this.summaries = summaries;
        this.config = config;
        this.outbox = outbox;
        this.clock = clock;
    }

    /**
     * x-protection contributor, project member. The project must be one that takes contributions
     * (PROJECT_NOT_ACTIVE), and the contributor under the daily limit (SUBMISSION_RATE_LIMITED).
     */
    @Transactional
    public ContributionView submit(Caller caller, UUID idempotencyKey, UUID projectId, UUID milestoneId,
                                   ContributionType type, Visibility visibility, VersionDraft draft,
                                   List<EvidenceDraft> evidence) {
        UUID person = caller.personId();
        draft.check(config.maxSkills());
        EvidenceDraft.check(evidence, "/evidence");
        Optional<UUID> earlier = idempotency.find(idempotencyKey, SUBMIT_OPERATION, caller.subject());
        if (earlier.isPresent()) {
            return views.of(access.load(earlier.get()), caller);
        }
        projects.membership(projectId, person).filter(ProjectMembership::active).orElseThrow(() ->
                Errors.forbidden(ContributionErrors.NOT_PROJECT_MEMBER, "Only project members can submit"));
        projects.project(projectId).filter(p -> p.acceptsContributions(config.submission().projectStates()))
                .orElseThrow(() -> Errors.conflict(ContributionErrors.PROJECT_NOT_ACTIVE,
                        "The project does not take contributions now"));
        requireAvailable(draft.skillIds());
        OffsetDateTime now = OffsetDateTime.now(clock);
        checkRate(person, now);

        Contribution c = Contribution.submit(Ids.newId(), person, projectId, milestoneId, type, visibility, now);
        contributions.save(c);
        ContributionVersion v = ContributionVersion.of(c.id(), 1, draft, person, now);
        contributions.addVersion(v);
        List<Evidence> items = evidence.stream().map(d -> Evidence.added(Ids.newId(), c.id(), 1, d)).toList();
        items.forEach(contributions::addEvidence);
        publishSubmitted(c, v, items);
        idempotency.remember(idempotencyKey, SUBMIT_OPERATION, caller.subject(), c.id());
        return new ContributionView(c, v, items);
    }

    /** x-protection signed-in; see {@link ContributionAccess} for who sees what. */
    @Transactional
    public ContributionView get(UUID id, Caller caller) {
        return views.of(access.visible(id, caller), caller);
    }

    /** x-protection contributor, own record, If-Match; SUBMITTED again with the new version. */
    @Transactional
    public ContributionView addVersion(UUID id, Caller caller, String ifMatch, VersionDraft draft) {
        Contribution c = access.own(id, caller);
        ETags.requireMatch(ifMatch, c.version());
        draft.check(config.maxSkills());
        Set<UUID> kept = contributions.findVersion(c.id(), c.currentVersion())
                .map(v -> Set.copyOf(v.skillIds())).orElse(Set.of());
        requireAvailable(draft.skillIds().stream().filter(s -> !kept.contains(s)).toList());
        int number = c.addVersion();
        contributions.save(c);
        ContributionVersion v = ContributionVersion.of(c.id(), number, draft, caller.personId(),
                OffsetDateTime.now(clock));
        contributions.addVersion(v);
        publishSubmitted(c, v, contributions.evidence(c.id()));
        return views.of(c, caller);
    }

    /** x-protection contributor, own record; the item joins the current version. */
    @Transactional
    public Evidence addEvidence(UUID id, Caller caller, EvidenceDraft draft) {
        Contribution c = access.own(id, caller);
        EvidenceDraft.check(List.of(draft), "");
        int number = c.evidenceVersion();
        Evidence e = Evidence.added(Ids.newId(), c.id(), number, draft);
        contributions.addEvidence(e);
        contributions.save(c);
        outbox.publish(ContributionEvents.EVIDENCE_ADDED, c.id(), new ContributionEvents.ContributionEvidenceAdded(
                c.id(), c.contributorId(), c.projectId(), number, List.of(EvidenceRef.of(e))));
        return e;
    }

    /** x-protection contributor, own record. */
    @Transactional
    public ContributionView setVisibility(UUID id, Caller caller, Visibility visibility) {
        Contribution c = access.own(id, caller);
        c.changeVisibility(visibility);
        contributions.save(c);
        return views.of(c, caller);
    }

    /** x-protection contributor, own record. */
    @Transactional
    public ContributionView withdraw(UUID id, Caller caller) {
        Contribution c = access.own(id, caller);
        c.withdraw();
        contributions.save(c);
        summaries.evictAfterCommit(c.contributorId());
        outbox.publish(ContributionEvents.WITHDRAWN, c.id(),
                new ContributionEvents.ContributionWithdrawn(c.id(), c.contributorId(), c.projectId()));
        return views.of(c, caller);
    }

    private void checkRate(UUID person, OffsetDateTime now) {
        Duration period = config.submission().period();
        List<OffsetDateTime> recent = contributions.submittedSince(person, now.minus(period));
        if (recent.size() >= config.submission().limit()) {
            long wait = Duration.between(now, recent.get(0).plus(period)).toSeconds();
            throw Errors.rateLimited(ContributionErrors.SUBMISSION_RATE_LIMITED, (int) Math.max(1, wait),
                    "At most " + config.submission().limit() + " submissions per " + period);
        }
    }

    private void publishSubmitted(Contribution c, ContributionVersion v, List<Evidence> items) {
        outbox.publish(ContributionEvents.SUBMITTED, c.id(), new ContributionEvents.ContributionSubmitted(c.id(),
                c.contributorId(), c.projectId(), c.type(), v.number(), v.skillIds(), EvidenceRef.of(items)));
    }

    /**
     * SKILL_NOT_AVAILABLE when a skill is unknown to the taxonomy or retired (#46). A new version may keep a skill
     * that was retired after it was first named; only the skills it adds are checked.
     */
    private void requireAvailable(List<UUID> skillIds) {
        Set<UUID> unavailable = skills.unavailable(skillIds);
        if (!unavailable.isEmpty()) {
            throw Errors.unprocessable(ContributionErrors.SKILL_NOT_AVAILABLE,
                    "Not in the taxonomy or retired: " + unavailable.stream().map(UUID::toString).sorted().toList());
        }
    }
}
