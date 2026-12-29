package org.ngplatform.trustsafety.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.trustsafety.application.port.Caller;
import org.ngplatform.trustsafety.application.port.IdentityChecks;
import org.ngplatform.trustsafety.application.port.IdentitySources;
import org.ngplatform.trustsafety.domain.CaseKind;
import org.ngplatform.trustsafety.domain.CasePriority;
import org.ngplatform.trustsafety.domain.IdentityCheck;
import org.ngplatform.trustsafety.domain.IdentityInputs;
import org.ngplatform.trustsafety.domain.IdentityReason;
import org.ngplatform.trustsafety.domain.IdentityRules;
import org.ngplatform.trustsafety.domain.IdentityStatus;
import org.ngplatform.trustsafety.domain.ModerationCase;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The GitHub identity check (Solution Design, Identity checks): run by the person or on RewardHeld; a failure
 * goes to a moderator only when the person asks (decided on #52). Publishes IdentityCheckPassed or
 * IdentityCheckFailed, which reward-service releases or keeps held rewards on.
 */
@ApplicationScoped
public class IdentityService {

    private final IdentityChecks checks;
    private final IdentitySources sources;
    private final IdentityResults results;
    private final CaseOpener opener;
    private final TrustSafetyConfig config;
    private final Clock clock;

    @Inject
    public IdentityService(IdentityChecks checks, IdentitySources sources, IdentityResults results,
                           CaseOpener opener, TrustSafetyConfig config, Clock clock) {
        this.checks = checks;
        this.sources = sources;
        this.results = results;
        this.opener = opener;
        this.config = config;
        this.clock = clock;
    }

    /** IDENTITY_CHECK_EXISTS once passed or in review; IDENTITY_CHECK_COOLDOWN shortly after a failure. */
    @Transactional
    public IdentityCheck start(Caller caller) {
        UUID person = caller.personId();
        OffsetDateTime now = now();
        Optional<IdentityCheck> existing = checks.lock(person);
        existing.ifPresent(c -> c.requireRetryable(config.identity().retryAfter(), now));
        return run(person, existing, now);
    }

    @Transactional
    public IdentityCheck mine(Caller caller) {
        return checks.ofPerson(caller.personId()).orElseThrow(Problems::identityCheckNotFound);
    }

    /** A FAILED check goes to a moderator through an IDENTITY case. */
    @Transactional
    public IdentityCheck requestReview(Caller caller) {
        UUID person = caller.personId();
        IdentityCheck check = checks.lock(person).orElseThrow(Problems::identityCheckNotFound);
        if (check.status() != IdentityStatus.FAILED) {
            check.requestReview(null);
        }
        ModerationCase c = opener.open(CaseKind.IDENTITY, CasePriority.NORMAL, "PERSON", person,
                Details.of("checkId", check.id(), "externalAccountId", check.externalAccountId(),
                        "reasons", check.reasons().stream().map(IdentityReason::name).toList()));
        check.requestReview(c.id());
        checks.update(check);
        return check;
    }

    /**
     * RewardHeld for lack of a passed check: runs the check unless one passed (published again, so reward-service
     * releases), is in review, or failed within the waiting period.
     */
    @Transactional(Transactional.TxType.MANDATORY)
    public void runFor(UUID personId) {
        OffsetDateTime now = now();
        Optional<IdentityCheck> existing = checks.lock(personId);
        if (existing.isPresent()) {
            IdentityCheck c = existing.get();
            if (c.passed()) {
                results.publish(c);
                return;
            }
            OffsetDateTime retry = c.retryAfter(config.identity().retryAfter());
            if (c.status() == IdentityStatus.IN_REVIEW || (retry != null && retry.isAfter(now))) {
                return;
            }
        }
        run(personId, existing, now);
    }

    private IdentityCheck run(UUID personId, Optional<IdentityCheck> existing, OffsetDateTime now) {
        IdentityInputs inputs = sources.inputs(personId);
        List<IdentityReason> failures = IdentityRules.failures(inputs, config.identity().minimumAccountAge(), now);
        IdentityCheck check;
        if (existing.isPresent()) {
            check = existing.get();
            check.rerun(inputs, failures, config.identity().retryAfter(), now);
            checks.update(check);
        } else {
            check = IdentityCheck.run(Ids.newId(), personId, inputs, failures, now);
            checks.save(check);
        }
        results.publish(check);
        return check;
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }
}
