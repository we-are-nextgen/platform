package org.ngplatform.trustsafety.domain;

import java.util.EnumSet;
import java.util.Set;

import static org.ngplatform.trustsafety.domain.CaseOutcome.ACTION_TAKEN;
import static org.ngplatform.trustsafety.domain.CaseOutcome.CLEARED;
import static org.ngplatform.trustsafety.domain.CaseOutcome.CONFIRMED;
import static org.ngplatform.trustsafety.domain.CaseOutcome.DISMISSED;
import static org.ngplatform.trustsafety.domain.CaseOutcome.FAILED;
import static org.ngplatform.trustsafety.domain.CaseOutcome.NO_ACTION;
import static org.ngplatform.trustsafety.domain.CaseOutcome.PASSED;
import static org.ngplatform.trustsafety.domain.CaseOutcome.REJECTED;
import static org.ngplatform.trustsafety.domain.CaseOutcome.REPLACE_CODE;
import static org.ngplatform.trustsafety.domain.CaseOutcome.UPHELD;
import static org.ngplatform.trustsafety.domain.CaseOutcome.VETTED;

/**
 * One moderation queue for every kind of case (decided on #52); each kind allows its own outcomes, as resolveCase
 * in the contract lists them.
 */
public enum CaseKind {
    VETTING(VETTED, REJECTED),
    DISPUTE(UPHELD, DISMISSED),
    REPORT(ACTION_TAKEN, DISMISSED),
    REWARD_PROBLEM(REPLACE_CODE, NO_ACTION, DISMISSED),
    INTEGRITY(CLEARED, CONFIRMED),
    APPEAL(UPHELD, DISMISSED),
    IDENTITY(PASSED, FAILED);

    private final Set<CaseOutcome> outcomes;

    CaseKind(CaseOutcome first, CaseOutcome... rest) {
        this.outcomes = EnumSet.of(first, rest);
    }

    public boolean allows(CaseOutcome outcome) {
        return outcomes.contains(outcome);
    }

    public Set<CaseOutcome> outcomes() {
        return Set.copyOf(outcomes);
    }
}
