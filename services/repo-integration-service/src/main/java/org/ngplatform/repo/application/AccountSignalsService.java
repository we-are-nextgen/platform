package org.ngplatform.repo.application;

import io.quarkus.cache.CacheResult;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.SharedErrorCodes;
import org.ngplatform.repo.application.port.AccountSignalsStore;
import org.ngplatform.repo.application.port.GitHub;
import org.ngplatform.repo.application.port.InstallationRepository;
import org.ngplatform.repo.application.port.SignalsCache;
import org.ngplatform.repo.domain.AccountSignals;
import org.ngplatform.repo.domain.Installation;
import org.ngplatform.repo.domain.RepoErrors;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * Public account signals for trust-safety-service's identity check (LLD 23.5). Answers are kept in
 * repo.account-signals (Redis, 24 hours), so one account costs at most one GitHub request a day. GitHub is asked
 * outside any transaction; the database is read and written in transactions of their own.
 */
@ApplicationScoped
public class AccountSignalsService {

    private final InstallationRepository installations;
    private final AccountSignalsStore store;
    private final GitHub gitHub;
    private final RepoConfig config;
    private final Clock clock = Clock.systemUTC();

    @Inject
    public AccountSignalsService(InstallationRepository installations, AccountSignalsStore store, GitHub gitHub,
                                 RepoConfig config) {
        this.installations = installations;
        this.store = store;
        this.gitHub = gitHub;
        this.config = config;
    }

    /**
     * The account's signals. An account GitHub no longer shows answers its last known signals marked suspended; one
     * never seen answers NOT_FOUND. Errors are not cached.
     */
    @CacheResult(cacheName = SignalsCache.NAME)
    public AccountSignals signals(long externalAccountId) {
        Installation through = QuarkusTransaction.requiringNew()
                .call(() -> installations.activeFor(externalAccountId))
                .orElseThrow(() -> Errors.unavailable(RepoErrors.PROVIDER_UNAVAILABLE,
                        (int) config.github().unavailableRetryAfter().toSeconds(),
                        "No active installation to read GitHub accounts through"));
        Optional<AccountSignals> read = gitHub.account(through.externalInstallationId(), externalAccountId);
        return QuarkusTransaction.requiringNew().call(() -> {
            AccountSignals signals = read.or(() -> store.find(externalAccountId)
                            .map(known -> known.gone(OffsetDateTime.now(clock))))
                    .orElseThrow(() -> Errors.notFound(SharedErrorCodes.NOT_FOUND,
                            "GitHub knows no account %d", externalAccountId));
            store.save(signals);
            return signals;
        });
    }
}
