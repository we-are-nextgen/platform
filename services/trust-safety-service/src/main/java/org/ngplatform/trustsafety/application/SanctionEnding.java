package org.ngplatform.trustsafety.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.trustsafety.application.TrustSafetyEvents.SanctionLifted;
import org.ngplatform.trustsafety.application.port.Sanctions;
import org.ngplatform.trustsafety.domain.Sanction;

import java.time.OffsetDateTime;

/**
 * Ends a sanction: lifted by a moderator or an upheld appeal, or expired. SanctionLifted is published once per
 * sanction and only when no other sanction of the same type is still active on the subject (asyncapi.yaml).
 */
@ApplicationScoped
public class SanctionEnding {

    private final Sanctions sanctions;
    private final Outbox outbox;

    @Inject
    public SanctionEnding(Sanctions sanctions, @PlatformModule("trust-safety") Outbox outbox) {
        this.sanctions = sanctions;
        this.outbox = outbox;
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public void lift(Sanction s, String reason, OffsetDateTime now) {
        s.lift(reason, now);
        ended(s);
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public void expire(Sanction s, OffsetDateTime now) {
        s.expire(now);
        ended(s);
    }

    private void ended(Sanction s) {
        sanctions.update(s);
        if (!sanctions.otherActive(s.subjectType(), s.subjectId(), s.type(), s.id())) {
            outbox.publish("SanctionLifted", s.id(), new SanctionLifted(s.id(), s.subjectType().name(),
                    s.subjectId(), s.type().name(), s.liftReason(), s.liftedAt()));
        }
    }
}
