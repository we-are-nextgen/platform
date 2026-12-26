package org.ngplatform.contribution.api;

import io.quarkus.security.Authenticated;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import org.ngplatform.contribution.api.generated.model.Attestation;
import org.ngplatform.contribution.api.generated.model.AttestationCreate;
import org.ngplatform.contribution.api.generated.model.Contribution;
import org.ngplatform.contribution.api.generated.model.ContributionCreate;
import org.ngplatform.contribution.api.generated.model.Dispute;
import org.ngplatform.contribution.api.generated.model.DisputeCreate;
import org.ngplatform.contribution.api.generated.model.Evidence;
import org.ngplatform.contribution.api.generated.model.EvidenceCreate;
import org.ngplatform.contribution.api.generated.model.VersionCreate;
import org.ngplatform.contribution.api.generated.model.VisibilityUpdate;
import org.ngplatform.contribution.api.generated.resources.ContributionsResource;
import org.ngplatform.contribution.application.AttestationService;
import org.ngplatform.contribution.application.ContributionService;
import org.ngplatform.contribution.application.DisputeService;
import org.ngplatform.contribution.application.Views.ContributionView;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.platform.security.RequiresAuthLevel;

import java.net.URI;
import java.util.UUID;

/**
 * /api/v1/contributions/**. Realm roles are checked here; ownership and project roles in the use cases
 * (x-protection levels of contracts/openapi.yaml, LLD 5 and 23.3).
 */
public class ContributionsResourceImpl implements ContributionsResource {

    @Inject
    ContributionService contributions;
    @Inject
    AttestationService attestations;
    @Inject
    DisputeService disputes;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;
    @Inject
    ResponseMeta meta;

    /** x-protection: contributor, project member (checked in the use case). */
    @Override
    @RolesAllowed(Roles.CONTRIBUTOR)
    public Contribution submitContribution(UUID idempotencyKey, ContributionCreate c, String acceptLanguage) {
        ContributionView view = contributions.submit(callers.required(), idempotencyKey, c.getProjectId(),
                c.getMilestoneId(), mapper.type(c.getType()), mapper.visibility(c.getVisibility()), mapper.draft(c),
                mapper.evidence(c.getEvidence()));
        meta.created(URI.create("/api/v1/contributions/" + view.contribution().id()))
                .etag(view.contribution().version());
        return mapper.contribution(view);
    }

    /** x-protection: signed-in; who sees what is decided in the use case. */
    @Override
    @Authenticated
    public Contribution getContribution(UUID contributionId, String acceptLanguage) {
        return withEtag(contributions.get(contributionId, callers.required()));
    }

    /** x-protection: contributor, own record, If-Match. */
    @Override
    @RolesAllowed(Roles.CONTRIBUTOR)
    public Contribution addVersion(UUID contributionId, String ifMatch, VersionCreate v, String acceptLanguage) {
        return withEtag(contributions.addVersion(contributionId, callers.required(), ifMatch, mapper.draft(v)));
    }

    /** x-protection: contributor, own record. */
    @Override
    @RolesAllowed(Roles.CONTRIBUTOR)
    public Evidence addEvidence(UUID contributionId, EvidenceCreate e, String acceptLanguage) {
        var item = contributions.addEvidence(contributionId, callers.required(), mapper.evidence(e));
        meta.created(URI.create("/api/v1/contributions/" + contributionId + "/evidence/" + item.id()));
        return mapper.evidence(item);
    }

    /** x-protection: contributor, own record. */
    @Override
    @RolesAllowed(Roles.CONTRIBUTOR)
    public Contribution setVisibility(UUID contributionId, VisibilityUpdate v, String acceptLanguage) {
        return withEtag(contributions.setVisibility(contributionId, callers.required(),
                mapper.visibility(v.getVisibility())));
    }

    /** x-protection: contributor, own record. */
    @Override
    @RolesAllowed(Roles.CONTRIBUTOR)
    public Contribution withdrawContribution(UUID contributionId, String acceptLanguage) {
        return withEtag(contributions.withdraw(contributionId, callers.required()));
    }

    /**
     * x-protection: project-role OWNER or MAINTAINER, step-up. The step-up is checked first; project role and
     * eligibility in the use case.
     */
    @Override
    @Authenticated
    @RequiresAuthLevel
    public Attestation attestContribution(UUID contributionId, UUID idempotencyKey, AttestationCreate a,
                                          String acceptLanguage) {
        var attestation = attestations.decide(contributionId, callers.required(), idempotencyKey,
                mapper.decision(a.getDecision()), a.getConfirmedSkillIds(), a.getLevel(), a.getComment());
        meta.created(URI.create("/api/v1/contributions/" + contributionId + "/attestations/" + attestation.id()));
        return mapper.attestation(attestation);
    }

    /** x-protection: project members, the verifier, staff moderator (checked in the use case). */
    @Override
    @Authenticated
    public Dispute raiseDispute(UUID contributionId, DisputeCreate d, String acceptLanguage) {
        var dispute = disputes.raise(contributionId, callers.required(), d.getReason());
        meta.created(URI.create("/api/v1/contributions/" + contributionId + "/disputes/" + dispute.id()));
        return mapper.dispute(dispute);
    }

    private Contribution withEtag(ContributionView view) {
        meta.etag(view.contribution().version());
        return mapper.contribution(view);
    }
}
