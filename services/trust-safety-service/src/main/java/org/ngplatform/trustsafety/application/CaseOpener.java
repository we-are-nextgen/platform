package org.ngplatform.trustsafety.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.trustsafety.application.TrustSafetyEvents.CaseOpened;
import org.ngplatform.trustsafety.application.port.Cases;
import org.ngplatform.trustsafety.domain.CaseKind;
import org.ngplatform.trustsafety.domain.CasePriority;
import org.ngplatform.trustsafety.domain.ModerationCase;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

/** Opens a case in the one moderation queue and publishes CaseOpened, in the caller's transaction. */
@ApplicationScoped
public class CaseOpener {

    private final Cases cases;
    private final Outbox outbox;
    private final Clock clock;

    @Inject
    public CaseOpener(Cases cases, @PlatformModule("trust-safety") Outbox outbox, Clock clock) {
        this.cases = cases;
        this.outbox = outbox;
        this.clock = clock;
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public ModerationCase open(CaseKind kind, CasePriority priority, String subjectType, UUID subjectId,
                               Map<String, Object> details) {
        ModerationCase c = ModerationCase.open(Ids.newId(), kind, priority, subjectType, subjectId, details,
                OffsetDateTime.now(clock));
        cases.save(c);
        outbox.publish("CaseOpened", c.id(), new CaseOpened(c.id(), kind.name(), subjectType, subjectId,
                priority.name()));
        return c;
    }
}
