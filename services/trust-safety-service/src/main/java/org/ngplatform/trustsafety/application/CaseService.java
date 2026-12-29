package org.ngplatform.trustsafety.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.FieldError;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.platform.rest.ETags;
import org.ngplatform.trustsafety.application.TrustSafetyEvents.CaseResolved;
import org.ngplatform.trustsafety.application.TrustSafetyEvents.DisputeResolved;
import org.ngplatform.trustsafety.application.TrustSafetyEvents.OrganisationVetted;
import org.ngplatform.trustsafety.application.TrustSafetyEvents.SanctionApplied;
import org.ngplatform.trustsafety.application.Views.CaseView;
import org.ngplatform.trustsafety.application.port.Caller;
import org.ngplatform.trustsafety.application.port.Cases;
import org.ngplatform.trustsafety.application.port.Cursors;
import org.ngplatform.trustsafety.application.port.IdempotencyStore;
import org.ngplatform.trustsafety.application.port.IdentityChecks;
import org.ngplatform.trustsafety.application.port.Page;
import org.ngplatform.trustsafety.application.port.Sanctions;
import org.ngplatform.trustsafety.domain.Appeal;
import org.ngplatform.trustsafety.domain.CaseKind;
import org.ngplatform.trustsafety.domain.CaseOutcome;
import org.ngplatform.trustsafety.domain.CaseStatus;
import org.ngplatform.trustsafety.domain.IdentityStatus;
import org.ngplatform.trustsafety.domain.ModerationCase;
import org.ngplatform.trustsafety.domain.Sanction;
import org.ngplatform.trustsafety.domain.SanctionSubject;
import org.ngplatform.trustsafety.domain.SanctionType;
import org.ngplatform.trustsafety.domain.TrustSafetyErrors;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The moderator's side (LLD 23.7, decided on #52): one queue of cases; assigning, notes, resolving with the
 * outcome the kind allows, and sanctions applied within a case. Resolving publishes CaseResolved and, by kind,
 * OrganisationVetted, DisputeResolved, SanctionLifted (an upheld appeal) or the identity check's result.
 */
@ApplicationScoped
public class CaseService {

    static final String SANCTION_OPERATION = "applySanction";

    private final Cases cases;
    private final Sanctions sanctions;
    private final IdentityChecks identityChecks;
    private final IdempotencyStore idempotency;
    private final SanctionEnding ending;
    private final IdentityResults identityResults;
    private final Outbox outbox;
    private final Clock clock;

    @Inject
    public CaseService(Cases cases, Sanctions sanctions, IdentityChecks identityChecks, IdempotencyStore idempotency,
                       SanctionEnding ending, IdentityResults identityResults,
                       @PlatformModule("trust-safety") Outbox outbox, Clock clock) {
        this.cases = cases;
        this.sanctions = sanctions;
        this.identityChecks = identityChecks;
        this.idempotency = idempotency;
        this.ending = ending;
        this.identityResults = identityResults;
        this.outbox = outbox;
        this.clock = clock;
    }

    @Transactional
    public Page<ModerationCase> queue(CaseKind kind, CaseStatus status, UUID assigneeId, boolean unassigned,
                                      String cursor, Integer limit) {
        int n = Cursors.limit(limit);
        return Cursors.page(cases.queue(kind, status, assigneeId, unassigned, Cursors.decode(cursor), n + 1), n,
                ModerationCase::id);
    }

    @Transactional
    public CaseView get(UUID caseId) {
        ModerationCase c = cases.find(caseId).orElseThrow(Problems::caseNotFound);
        return new CaseView(c, cases.notes(caseId), sanctions.idsOfCase(caseId));
    }

    /** OPEN becomes IN_REVIEW; the assignee is the caller unless named. */
    @Transactional
    public ModerationCase assign(UUID caseId, String ifMatch, UUID assigneeId, Caller caller) {
        ModerationCase c = cases.lock(caseId).orElseThrow(Problems::caseNotFound);
        ETags.requireMatch(ifMatch, c.version());
        UUID assignee = assigneeId != null ? assigneeId : caller.personId();
        requireOtherReviewer(c, assignee);
        c.assign(assignee);
        cases.update(c);
        return c;
    }

    @Transactional
    public Cases.Note addNote(UUID caseId, String text, Caller caller) {
        cases.find(caseId).orElseThrow(Problems::caseNotFound);
        Cases.Note note = new Cases.Note(Ids.newId(), caseId, caller.personId(), text, now());
        cases.addNote(note);
        return note;
    }

    @Transactional
    public ModerationCase resolve(UUID caseId, String ifMatch, CaseOutcome outcome, String reason, Caller caller) {
        ModerationCase c = cases.lock(caseId).orElseThrow(Problems::caseNotFound);
        ETags.requireMatch(ifMatch, c.version());
        UUID moderator = caller.personId();
        requireOtherReviewer(c, moderator);
        OffsetDateTime now = now();
        c.resolve(outcome, reason, moderator, now);
        cases.update(c);
        switch (c.kind()) {
            case VETTING -> outbox.publish("OrganisationVetted", c.subjectId(),
                    new OrganisationVetted(c.subjectId(), outcome.name(), c.id(), reason));
            case DISPUTE -> outbox.publish("DisputeResolved", c.subjectId(), new DisputeResolved(c.id(),
                    c.detailId("disputeId"), c.subjectId(), outcome.name(), moderator));
            case APPEAL -> decideAppeal(c, outcome == CaseOutcome.UPHELD, reason, now);
            case IDENTITY -> decideIdentity(c, outcome == CaseOutcome.PASSED, now);
            default -> {
                // REPORT, REWARD_PROBLEM, INTEGRITY: CaseResolved only; integrity flags are cleared in
                // contribution-service (decided on #52), reward problems by reward-service on CaseResolved
            }
        }
        outbox.publish("CaseResolved", c.id(), new CaseResolved(c.id(), c.kind().name(), c.subjectType(),
                c.subjectId(), outcome.name()));
        return c;
    }

    /**
     * A sanction within an unresolved case; the subject defaults to the case's subject when that is a person,
     * organisation or project. Publishes SanctionApplied.
     */
    @Transactional
    public Sanction applySanction(UUID caseId, UUID idempotencyKey, SanctionSubject subjectType, UUID subjectId,
                                  SanctionType type, String reason, OffsetDateTime until, Caller caller) {
        Optional<UUID> earlier = idempotency.find(idempotencyKey, SANCTION_OPERATION, caller.subject());
        if (earlier.isPresent()) {
            return sanctions.find(earlier.get()).orElseThrow();
        }
        ModerationCase c = cases.lock(caseId).orElseThrow(Problems::caseNotFound);
        c.requireUnresolved();
        if ((subjectType == null) != (subjectId == null)) {
            throw Errors.validation(List.of(new FieldError(subjectType == null ? "subjectType" : "subjectId",
                    "REQUIRED", "Give both subjectType and subjectId, or neither")));
        }
        SanctionSubject type0 = subjectType;
        UUID id0 = subjectId;
        if (type0 == null) {
            type0 = subjectOf(c);
            id0 = c.subjectId();
        }
        OffsetDateTime now = now();
        if (until != null && !until.isAfter(now)) {
            throw Errors.validation(List.of(new FieldError("until", "IN_THE_PAST", "until must be in the future")));
        }
        Sanction s = Sanction.apply(Ids.newId(), caseId, type0, id0, type, reason, until, caller.personId(), now);
        sanctions.save(s);
        outbox.publish("SanctionApplied", s.id(), new SanctionApplied(s.id(), type0.name(), id0, type.name(), reason,
                until));
        idempotency.remember(idempotencyKey, SANCTION_OPERATION, caller.subject(), s.id());
        return s;
    }

    private static SanctionSubject subjectOf(ModerationCase c) {
        try {
            return SanctionSubject.valueOf(c.subjectType());
        } catch (IllegalArgumentException e) {
            throw Errors.validation(List.of(new FieldError("subjectId", "REQUIRED",
                    "This case is about a " + c.subjectType() + "; name the person, organisation or project")));
        }
    }

    /** Appeals are decided by a moderator other than the one who applied the sanction (LLD 23.7). */
    private void requireOtherReviewer(ModerationCase c, UUID moderator) {
        if (c.kind() != CaseKind.APPEAL) {
            return;
        }
        UUID appliedBy = sanctions.find(c.subjectId()).map(Sanction::appliedBy).orElse(null);
        if (moderator.equals(appliedBy)) {
            throw Errors.forbidden(TrustSafetyErrors.APPEAL_REVIEWER_NOT_ALLOWED,
                    "The moderator who applied the sanction cannot review its appeal");
        }
    }

    private void decideAppeal(ModerationCase c, boolean upheld, String reason, OffsetDateTime now) {
        Appeal appeal = sanctions.appealOfCase(c.id()).orElseThrow();
        appeal.decide(upheld, now);
        sanctions.updateAppeal(appeal);
        if (upheld) {
            sanctions.lock(appeal.sanctionId()).filter(Sanction::active)
                    .ifPresent(s -> ending.lift(s, shorten("Appeal upheld: " + reason), now));
        }
    }

    private void decideIdentity(ModerationCase c, boolean passed, OffsetDateTime now) {
        identityChecks.lock(c.subjectId()).filter(check -> check.status() == IdentityStatus.IN_REVIEW)
                .ifPresent(check -> {
                    check.decide(passed, now);
                    identityChecks.update(check);
                    identityResults.publish(check);
                });
    }

    private static String shorten(String text) {
        return text.length() <= 200 ? text : text.substring(0, 200);
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }
}
