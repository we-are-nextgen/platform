package org.ngplatform.trustsafety.api;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.platform.security.RequiresAuthLevel;
import org.ngplatform.trustsafety.api.generated.model.CaseAssignment;
import org.ngplatform.trustsafety.api.generated.model.CaseDetail;
import org.ngplatform.trustsafety.api.generated.model.CaseKind;
import org.ngplatform.trustsafety.api.generated.model.CaseNote;
import org.ngplatform.trustsafety.api.generated.model.CasePage;
import org.ngplatform.trustsafety.api.generated.model.CaseResolution;
import org.ngplatform.trustsafety.api.generated.model.CaseStatus;
import org.ngplatform.trustsafety.api.generated.model.ModelCase;
import org.ngplatform.trustsafety.api.generated.model.NoteCreate;
import org.ngplatform.trustsafety.api.generated.model.Sanction;
import org.ngplatform.trustsafety.api.generated.model.SanctionCreate;
import org.ngplatform.trustsafety.api.generated.resources.CasesResource;
import org.ngplatform.trustsafety.application.CaseService;
import org.ngplatform.trustsafety.application.SanctionService;
import org.ngplatform.trustsafety.domain.CaseOutcome;
import org.ngplatform.trustsafety.domain.SanctionSubject;
import org.ngplatform.trustsafety.domain.SanctionType;

import java.util.UUID;

/** /api/v1/cases/**: moderators; resolving and sanctioning need step-up (contract #52). */
public class CasesResourceImpl implements CasesResource {

    @Inject
    CaseService cases;
    @Inject
    SanctionService sanctions;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;
    @Inject
    ResponseMeta meta;

    @Override
    @RolesAllowed(Roles.MODERATOR)
    public CasePage listCases(CaseKind kind, CaseStatus status, UUID assigneeId, Boolean unassigned, String cursor,
                              Integer limit, String acceptLanguage) {
        return mapper.cases(cases.queue(
                kind == null ? null : org.ngplatform.trustsafety.domain.CaseKind.valueOf(kind.value()),
                status == null ? null : org.ngplatform.trustsafety.domain.CaseStatus.valueOf(status.value()),
                assigneeId, Boolean.TRUE.equals(unassigned), cursor, limit));
    }

    @Override
    @RolesAllowed(Roles.MODERATOR)
    public CaseDetail getCase(UUID caseId, String acceptLanguage) {
        var view = cases.get(caseId);
        meta.etag(view.moderationCase().version());
        return mapper.detail(view);
    }

    @Override
    @RolesAllowed(Roles.MODERATOR)
    public ModelCase assignCase(UUID caseId, String ifMatch, CaseAssignment body, String acceptLanguage) {
        var c = cases.assign(caseId, ifMatch, body.getAssigneeId(), callers.required());
        meta.etag(c.version());
        return mapper.moderationCase(c);
    }

    @Override
    @RolesAllowed(Roles.MODERATOR)
    public CaseNote addCaseNote(UUID caseId, NoteCreate body, String acceptLanguage) {
        meta.status(201);
        return mapper.note(cases.addNote(caseId, body.getText(), callers.required()));
    }

    @Override
    @RolesAllowed(Roles.MODERATOR)
    @RequiresAuthLevel
    public ModelCase resolveCase(UUID caseId, String ifMatch, CaseResolution body, String acceptLanguage) {
        var c = cases.resolve(caseId, ifMatch, CaseOutcome.valueOf(body.getOutcome().value()), body.getReason(),
                callers.required());
        meta.etag(c.version());
        return mapper.moderationCase(c);
    }

    @Override
    @RolesAllowed(Roles.MODERATOR)
    @RequiresAuthLevel
    public Sanction applySanction(UUID caseId, UUID idempotencyKey, SanctionCreate body, String acceptLanguage) {
        var s = cases.applySanction(caseId, idempotencyKey,
                body.getSubjectType() == null ? null : SanctionSubject.valueOf(body.getSubjectType().value()),
                body.getSubjectId(), SanctionType.valueOf(body.getType().value()), body.getReason(), body.getUntil(),
                callers.required());
        meta.status(201);
        return mapper.sanction(sanctions.view(s));
    }
}
