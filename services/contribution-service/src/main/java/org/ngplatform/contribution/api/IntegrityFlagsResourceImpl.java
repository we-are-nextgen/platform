package org.ngplatform.contribution.api;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import org.ngplatform.contribution.api.generated.model.FlagResolution;
import org.ngplatform.contribution.api.generated.model.IntegrityFlag;
import org.ngplatform.contribution.api.generated.model.IntegrityFlagKind;
import org.ngplatform.contribution.api.generated.model.IntegrityFlagPage;
import org.ngplatform.contribution.api.generated.resources.IntegrityFlagsResource;
import org.ngplatform.contribution.application.IntegrityFlagService;
import org.ngplatform.contribution.domain.IntegrityFlagStatus;

import java.util.UUID;

/** /api/v1/integrity-flags/**: x-protection staff moderator. */
public class IntegrityFlagsResourceImpl implements IntegrityFlagsResource {

    @Inject
    IntegrityFlagService flags;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;

    @Override
    @RolesAllowed(Roles.MODERATOR)
    public IntegrityFlagPage listIntegrityFlags(String status, IntegrityFlagKind kind, String cursor, Integer limit,
                                                String acceptLanguage) {
        return mapper.flagPage(flags.list(mapper.flagStatus(status), mapper.flagKind(kind), cursor, limit));
    }

    @Override
    @RolesAllowed(Roles.MODERATOR)
    public IntegrityFlag resolveIntegrityFlag(UUID flagId, FlagResolution resolution, String acceptLanguage) {
        return mapper.flag(flags.resolve(flagId, callers.required(),
                IntegrityFlagStatus.valueOf(resolution.getDecision().value()), resolution.getComment()));
    }
}
