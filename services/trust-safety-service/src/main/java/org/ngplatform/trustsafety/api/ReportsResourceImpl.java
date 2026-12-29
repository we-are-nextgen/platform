package org.ngplatform.trustsafety.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.trustsafety.api.generated.model.Report;
import org.ngplatform.trustsafety.api.generated.model.ReportCreate;
import org.ngplatform.trustsafety.api.generated.resources.ReportsResource;
import org.ngplatform.trustsafety.application.ReportService;
import org.ngplatform.trustsafety.domain.ReportCategory;

import java.util.UUID;

/** /api/v1/reports: any signed-in person. */
public class ReportsResourceImpl implements ReportsResource {

    @Inject
    ReportService reports;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;
    @Inject
    ResponseMeta meta;

    @Override
    @Authenticated
    public Report createReport(UUID idempotencyKey, ReportCreate body, String acceptLanguage) {
        meta.status(201);
        return mapper.report(reports.create(idempotencyKey, body.getSubjectType().value(), body.getSubjectId(),
                ReportCategory.valueOf(body.getCategory().value()), body.getDetail(), callers.required()));
    }
}
