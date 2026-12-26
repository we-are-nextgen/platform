package org.ngplatform.contribution.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.ngplatform.contribution.application.events.ContributionEvents;
import org.ngplatform.contribution.application.port.AttestationRepository;
import org.ngplatform.contribution.application.port.Caller;
import org.ngplatform.contribution.application.port.ContributionRepository;
import org.ngplatform.contribution.application.port.Cursors;
import org.ngplatform.contribution.application.port.IntegrityFlagRepository;
import org.ngplatform.contribution.application.port.Page;
import org.ngplatform.contribution.domain.ContributionErrors;
import org.ngplatform.contribution.domain.IntegrityFlag;
import org.ngplatform.contribution.domain.IntegrityFlagKind;
import org.ngplatform.contribution.domain.IntegrityFlagStatus;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.FieldError;
import org.ngplatform.platform.events.Outbox;
import org.ngplatform.platform.events.PlatformModule;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Moderators review integrity flags (LLD 23.3). Clearing a RECIPROCITY flag lets its attestation count towards
 * skill levels; IntegrityFlagCleared tells skill-service.
 */
@ApplicationScoped
public class IntegrityFlagService {

    private final IntegrityFlagRepository flags;
    private final AttestationRepository attestations;
    private final ContributionRepository contributions;
    private final Outbox outbox;
    private final Clock clock;

    @Inject
    public IntegrityFlagService(IntegrityFlagRepository flags, AttestationRepository attestations,
                                ContributionRepository contributions, @PlatformModule("contribution") Outbox outbox,
                                Clock clock) {
        this.flags = flags;
        this.attestations = attestations;
        this.contributions = contributions;
        this.outbox = outbox;
        this.clock = clock;
    }

    /** x-protection staff moderator. */
    @Transactional
    public Page<IntegrityFlag> list(IntegrityFlagStatus status, IntegrityFlagKind kind, String cursor,
                                    Integer limit) {
        int max = Cursors.limit(limit);
        return Cursors.page(flags.list(status, kind, Cursors.decode(cursor), max + 1), max, IntegrityFlag::id);
    }

    /**
     * x-protection staff moderator. A flag is decided once: repeating the same decision returns the flag
     * unchanged, a different one answers VALIDATION_FAILED.
     */
    @Transactional
    public IntegrityFlag resolve(UUID flagId, Caller caller, IntegrityFlagStatus decision, String comment) {
        IntegrityFlag flag = flags.findFlag(flagId).orElseThrow(() ->
                Errors.notFound(ContributionErrors.INTEGRITY_FLAG_NOT_FOUND, "No integrity flag " + flagId));
        if (!flag.isOpen()) {
            if (flag.status() == decision) {
                return flag;
            }
            throw Errors.validation(List.of(new FieldError("decision", "INVALID",
                    "The flag was already " + flag.status())));
        }
        flags.resolve(flagId, decision, caller.personIdOrNull(), comment, OffsetDateTime.now(clock));
        if (decision == IntegrityFlagStatus.CLEARED) {
            if (flag.kind() == IntegrityFlagKind.RECIPROCITY && flag.attestationId() != null) {
                attestations.countForSkills(flag.attestationId());
            }
            UUID contributor = contributions.findById(flag.contributionId()).orElseThrow().contributorId();
            outbox.publish(ContributionEvents.INTEGRITY_FLAG_CLEARED, flag.contributionId(),
                    new ContributionEvents.IntegrityFlagCleared(flagId, flag.contributionId(), contributor));
        }
        return flags.findFlag(flagId).orElseThrow();
    }
}
