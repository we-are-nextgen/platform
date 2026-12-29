package org.ngplatform.trustsafety.api;

import jakarta.enterprise.context.ApplicationScoped;
import org.ngplatform.trustsafety.api.generated.model.Appeal;
import org.ngplatform.trustsafety.api.generated.model.CaseDetail;
import org.ngplatform.trustsafety.api.generated.model.CaseKind;
import org.ngplatform.trustsafety.api.generated.model.CaseNote;
import org.ngplatform.trustsafety.api.generated.model.CaseOutcome;
import org.ngplatform.trustsafety.api.generated.model.CasePage;
import org.ngplatform.trustsafety.api.generated.model.CasePriority;
import org.ngplatform.trustsafety.api.generated.model.CaseStatus;
import org.ngplatform.trustsafety.api.generated.model.IdentityCheck;
import org.ngplatform.trustsafety.api.generated.model.IdentityCheckReason;
import org.ngplatform.trustsafety.api.generated.model.ModelCase;
import org.ngplatform.trustsafety.api.generated.model.Report;
import org.ngplatform.trustsafety.api.generated.model.Sanction;
import org.ngplatform.trustsafety.api.generated.model.SanctionPage;
import org.ngplatform.trustsafety.api.generated.model.SanctionSubject;
import org.ngplatform.trustsafety.api.generated.model.SanctionType;
import org.ngplatform.trustsafety.application.Views.CaseView;
import org.ngplatform.trustsafety.application.Views.SanctionView;
import org.ngplatform.trustsafety.application.port.Cases;
import org.ngplatform.trustsafety.application.port.Page;
import org.ngplatform.trustsafety.application.port.Reports;
import org.ngplatform.trustsafety.domain.IdentityStatus;
import org.ngplatform.trustsafety.domain.ModerationCase;

import java.time.Duration;
import java.util.LinkedHashMap;

/** Between use-case types and the generated models; written by hand (LLD 23.9). */
@ApplicationScoped
public class ApiMapper {

    public ModelCase moderationCase(ModerationCase c) {
        var out = new ModelCase();
        out.setId(c.id());
        out.setKind(CaseKind.fromString(c.kind().name()));
        out.setStatus(CaseStatus.fromString(c.status().name()));
        out.setPriority(CasePriority.fromString(c.priority().name()));
        out.setSubjectType(c.subjectType());
        out.setSubjectId(c.subjectId());
        out.setAssigneeId(c.assigneeId());
        out.setOutcome(c.outcome() == null ? null : CaseOutcome.fromString(c.outcome().name()));
        out.setReason(c.reason());
        out.setOpenedAt(c.openedAt());
        out.setResolvedAt(c.resolvedAt());
        out.setVersion(c.version());
        return out;
    }

    public CasePage cases(Page<ModerationCase> page) {
        var out = new CasePage();
        out.setItems(page.items().stream().map(this::moderationCase).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }

    public CaseDetail detail(CaseView view) {
        ModerationCase c = view.moderationCase();
        var out = new CaseDetail();
        out.setId(c.id());
        out.setKind(CaseKind.fromString(c.kind().name()));
        out.setStatus(CaseStatus.fromString(c.status().name()));
        out.setPriority(CasePriority.fromString(c.priority().name()));
        out.setSubjectType(c.subjectType());
        out.setSubjectId(c.subjectId());
        out.setAssigneeId(c.assigneeId());
        out.setOutcome(c.outcome() == null ? null : CaseOutcome.fromString(c.outcome().name()));
        out.setReason(c.reason());
        out.setOpenedAt(c.openedAt());
        out.setResolvedAt(c.resolvedAt());
        out.setVersion(c.version());
        out.setDetails(new LinkedHashMap<>(c.details()));
        out.setNotes(view.notes().stream().map(this::note).toList());
        out.setSanctionIds(view.sanctionIds());
        return out;
    }

    public CaseNote note(Cases.Note n) {
        var out = new CaseNote();
        out.setId(n.id());
        out.setAuthorId(n.authorId());
        out.setText(n.text());
        out.setCreatedAt(n.createdAt());
        return out;
    }

    public Sanction sanction(SanctionView view) {
        var s = view.sanction();
        var out = new Sanction();
        out.setId(s.id());
        out.setSubjectType(SanctionSubject.fromString(s.subjectType().name()));
        out.setSubjectId(s.subjectId());
        out.setType(SanctionType.fromString(s.type().name()));
        out.setReason(s.reason());
        out.setUntil(s.until());
        out.setStatus(Sanction.StatusEnum.fromString(s.status().name()));
        out.setAppliedAt(s.appliedAt());
        out.setLiftedAt(s.liftedAt());
        out.setAppealStatus(Sanction.AppealStatusEnum.fromString(view.appealStatus()));
        return out;
    }

    public SanctionPage sanctions(Page<SanctionView> page) {
        var out = new SanctionPage();
        out.setItems(page.items().stream().map(this::sanction).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }

    public Appeal appeal(org.ngplatform.trustsafety.domain.Appeal a) {
        var out = new Appeal();
        out.setId(a.id());
        out.setSanctionId(a.sanctionId());
        out.setStatus(Appeal.StatusEnum.fromString(a.status().name()));
        out.setCreatedAt(a.createdAt());
        out.setDecidedAt(a.decidedAt());
        return out;
    }

    public Report report(Reports.Report r) {
        var out = new Report();
        out.setId(r.id());
        out.setSubjectType(Report.SubjectTypeEnum.fromString(r.subjectType()));
        out.setSubjectId(r.subjectId());
        out.setCategory(Report.CategoryEnum.fromString(r.category()));
        out.setCreatedAt(r.createdAt());
        return out;
    }

    public IdentityCheck identityCheck(org.ngplatform.trustsafety.domain.IdentityCheck c, Duration retryAfter) {
        var out = new IdentityCheck();
        out.setId(c.id());
        out.setProvider(IdentityCheck.ProviderEnum.fromString(org.ngplatform.trustsafety.domain.IdentityCheck.PROVIDER));
        out.setStatus(IdentityCheck.StatusEnum.fromString(c.status().name()));
        out.setReasons(c.reasons().stream().map(r -> IdentityCheckReason.fromString(r.name())).toList());
        out.setCheckedAt(c.checkedAt());
        out.setRetryAfter(c.status() == IdentityStatus.FAILED ? c.retryAfter(retryAfter) : null);
        return out;
    }
}
