package org.ngplatform.repo.application.port;

import org.ngplatform.repo.domain.AccountSignals;

import java.util.Optional;

/** account_signals (LLD 23.5): the last signals read for each account. */
public interface AccountSignalsStore {

    Optional<AccountSignals> find(long externalAccountId);

    void save(AccountSignals signals);
}
