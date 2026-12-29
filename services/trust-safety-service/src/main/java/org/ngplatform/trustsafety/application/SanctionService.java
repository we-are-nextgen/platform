package org.ngplatform.trustsafety.application;

import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.trustsafety.application.Views.SanctionView;
import org.ngplatform.trustsafety.application.port.Caller;
import org.ngplatform.trustsafety.application.port.Cursors;
import org.ngplatform.trustsafety.application.port.IdempotencyStore;
import org.ngplatform.trustsafety.application.port.Page;
import org.ngplatform.trustsafety.application.port.Sanctions;
import org.ngplatform.trustsafety.domain.Appeal;
import org.ngplatform.trustsafety.domain.AppealStatus;
import org.ngplatform.trustsafety.domain.CaseKind;
import org.ngplatform.trustsafety.domain.CasePriority;
import org.ngplatform.trustsafety.domain.ModerationCase;
import org.ngplatform.trustsafety.domain.Sanction;
import org.ngplatform.trustsafety.domain.TrustSafetyErrors;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Lifting sanctions, appeals by the sanctioned person or an owner of the sanctioned organisation (only PERSON and
 * ORGANISATION sanctions in wave 1, decided on #52), the caller's own sanctions, and ending expired sanctions.
 */
@ApplicationScoped
public class SanctionService {

    static final String APPEAL_OPERATION = "appealSanction";
    static final String OWNER = "OWNER";
    private static final Logger LOG = Logger.getLogger(SanctionService.class);

    private final Sanctions sanctions;
    private final SanctionEnding ending;
    private final CaseOpener opener;
    private final IdempotencyStore idempotency;
    private final TrustSafetyConfig config;
    private final Clock clock;

    @Inject
    public SanctionService(Sanctions sanctions, SanctionEnding ending, CaseOpener opener,
                           IdempotencyStore idempotency, TrustSafetyConfig config, Clock clock) {
        this.sanctions = sanctions;
        this.ending = ending;
        this.opener = opener;
        this.idempotency = idempotency;
        this.config = config;
        this.clock = clock;
    }

    @Transactional
    public SanctionView lift(UUID sanctionId, String reason, Caller caller) {
        caller.personId();
        Sanction s = sanctions.lock(sanctionId).orElseThrow(Problems::sanctionNotFound);
        ending.lift(s, reason, now());
        return view(s);
    }

    /** Opens an APPEAL case about the sanction; one appeal per sanction, only while it is active. */
    @Transactional
    public Appeal appeal(UUID sanctionId, UUID idempotencyKey, String statement, Caller caller) {
        UUID appellant = caller.personId();
        Optional<UUID> earlier = idempotency.find(idempotencyKey, APPEAL_OPERATION, caller.subject());
        if (earlier.isPresent()) {
            return sanctions.appealOf(earlier.get()).orElseThrow();
        }
        Sanction s = sanctions.lock(sanctionId).filter(x -> mayAppeal(x, caller)).orElseThrow(Problems::sanctionNotFound);
        s.requireActive();
        if (sanctions.appealOf(sanctionId).isPresent()) {
            throw Errors.conflict(TrustSafetyErrors.APPEAL_EXISTS, "This sanction already has an appeal");
        }
        UUID appealId = Ids.newId();
        ModerationCase c = opener.open(CaseKind.APPEAL, CasePriority.NORMAL, "SANCTION", sanctionId,
                Details.of("appealId", appealId, "appellantId", appellant, "sanctionType", s.type().name(),
                        "sanctionSubjectType", s.subjectType().name(), "sanctionSubjectId", s.subjectId(),
                        "appliedBy", s.appliedBy(), "statement", statement));
        Appeal a = new Appeal(appealId, sanctionId, c.id(), appellant, statement, AppealStatus.OPEN, now(), null);
        sanctions.saveAppeal(a);
        idempotency.remember(idempotencyKey, APPEAL_OPERATION, caller.subject(), sanctionId);
        return a;
    }

    /** Sanctions on the caller and on organisations they own, newest first. */
    @Transactional
    public Page<SanctionView> mine(Caller caller, String cursor, Integer limit) {
        int n = Cursors.limit(limit);
        List<Sanction> rows = sanctions.ofSubjects(caller.personId(), caller.organisationsWith(OWNER),
                Cursors.decode(cursor), n + 1);
        return Cursors.page(rows, n, Sanction::id).map(this::view);
    }

    /** Ends sanctions whose until date passed, each in its own transaction. */
    public int expireDue() {
        OffsetDateTime now = now();
        List<UUID> due = QuarkusTransaction.requiringNew().call(() -> sanctions.due(now, config.jobs().batch()));
        int ended = 0;
        for (UUID id : due) {
            try {
                ended += QuarkusTransaction.requiringNew().call(() -> sanctions.lock(id)
                        .filter(s -> s.active() && s.until() != null && !s.until().isAfter(now))
                        .map(s -> {
                            ending.expire(s, now);
                            return 1;
                        }).orElse(0));
            } catch (RuntimeException e) {
                LOG.warnf(e, "Could not end expired sanction %s", id);
            }
        }
        return ended;
    }

    public SanctionView view(Sanction s) {
        return new SanctionView(s, sanctions.appealOf(s.id()).map(a -> a.status().name()).orElse("NONE"));
    }

    private static boolean mayAppeal(Sanction s, Caller caller) {
        return switch (s.subjectType()) {
            case PERSON -> s.subjectId().equals(caller.personId());
            case ORGANISATION -> caller.hasOrgRole(s.subjectId(), OWNER);
            case PROJECT -> false;
        };
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }
}
