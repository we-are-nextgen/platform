package org.ngplatform.trustsafety.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.trustsafety.application.port.Caller;
import org.ngplatform.trustsafety.application.port.IdempotencyStore;
import org.ngplatform.trustsafety.application.port.Reports;
import org.ngplatform.trustsafety.domain.CaseKind;
import org.ngplatform.trustsafety.domain.CasePriority;
import org.ngplatform.trustsafety.domain.ModerationCase;
import org.ngplatform.trustsafety.domain.ReportCategory;
import org.ngplatform.trustsafety.domain.TrustSafetyErrors;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Any signed-in person reports a person, organisation, project or contribution; each report opens a REPORT case. */
@ApplicationScoped
public class ReportService {

    static final String OPERATION = "createReport";
    static final Duration WINDOW = Duration.ofHours(24);

    private final Reports reports;
    private final CaseOpener opener;
    private final IdempotencyStore idempotency;
    private final TrustSafetyConfig config;
    private final Clock clock;

    @Inject
    public ReportService(Reports reports, CaseOpener opener, IdempotencyStore idempotency, TrustSafetyConfig config,
                         Clock clock) {
        this.reports = reports;
        this.opener = opener;
        this.idempotency = idempotency;
        this.config = config;
        this.clock = clock;
    }

    @Transactional
    public Reports.Report create(UUID idempotencyKey, String subjectType, UUID subjectId, ReportCategory category,
                                 String detail, Caller caller) {
        UUID reporter = caller.personId();
        Optional<UUID> earlier = idempotency.find(idempotencyKey, OPERATION, caller.subject());
        if (earlier.isPresent()) {
            return reports.find(earlier.get());
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        if (reports.countSince(reporter, now.minus(WINDOW)) >= config.reports().dailyLimit()) {
            throw Errors.rateLimited(TrustSafetyErrors.REPORT_RATE_LIMITED, (int) WINDOW.toSeconds(),
                    "At most %d reports in 24 hours".formatted(config.reports().dailyLimit()));
        }
        CasePriority priority = config.reports().highPriority().contains(category.name())
                ? CasePriority.HIGH : CasePriority.NORMAL;
        UUID reportId = Ids.newId();
        ModerationCase c = opener.open(CaseKind.REPORT, priority, subjectType, subjectId,
                Details.of("reportId", reportId, "category", category.name(), "reporterId", reporter,
                        "detail", detail));
        Reports.Report r = new Reports.Report(reportId, c.id(), reporter, subjectType, subjectId, category.name(),
                detail, now);
        reports.save(r);
        idempotency.remember(idempotencyKey, OPERATION, caller.subject(), reportId);
        return r;
    }
}
