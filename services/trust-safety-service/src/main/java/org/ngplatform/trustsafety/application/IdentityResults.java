package org.ngplatform.trustsafety.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.trustsafety.application.TrustSafetyEvents.IdentityCheckFailed;
import org.ngplatform.trustsafety.application.TrustSafetyEvents.IdentityCheckPassed;
import org.ngplatform.trustsafety.domain.IdentityCheck;
import org.ngplatform.trustsafety.domain.IdentityReason;
import org.ngplatform.trustsafety.domain.IdentityStatus;

/** Publishes IdentityCheckPassed or IdentityCheckFailed for a check's current result; nothing while IN_REVIEW. */
@ApplicationScoped
public class IdentityResults {

    private final Outbox outbox;

    @Inject
    public IdentityResults(@PlatformModule("trust-safety") Outbox outbox) {
        this.outbox = outbox;
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public void publish(IdentityCheck c) {
        if (c.status() == IdentityStatus.PASSED) {
            outbox.publish("IdentityCheckPassed", c.personId(),
                    new IdentityCheckPassed(c.personId(), IdentityCheck.PROVIDER, c.checkedAt()));
        } else if (c.status() == IdentityStatus.FAILED) {
            outbox.publish("IdentityCheckFailed", c.personId(), new IdentityCheckFailed(c.personId(),
                    IdentityCheck.PROVIDER, c.reasons().stream().map(IdentityReason::name).toList(), c.checkedAt()));
        }
    }
}
