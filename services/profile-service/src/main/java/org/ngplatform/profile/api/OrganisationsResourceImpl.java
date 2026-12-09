package org.ngplatform.profile.api;

import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.profile.api.generated.model.MembershipSummaryPage;
import org.ngplatform.profile.api.generated.model.Organisation;
import org.ngplatform.profile.api.generated.model.OrganisationCreate;
import org.ngplatform.profile.api.generated.model.OrganisationUpdate;
import org.ngplatform.profile.api.generated.resources.OrganisationsResource;
import org.ngplatform.profile.application.OrganisationService;
import org.ngplatform.profile.application.Views;

import java.net.URI;
import java.util.UUID;

/** /api/v1/organisations and /api/v1/me/organisations. */
public class OrganisationsResourceImpl implements OrganisationsResource {

    @Inject
    OrganisationService organisations;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;
    @Inject
    ResponseMeta meta;

    /** x-protection: contributor. */
    @Override
    @RolesAllowed(Roles.CONTRIBUTOR)
    public Organisation createOrganisation(UUID idempotencyKey, OrganisationCreate organisationCreate,
                                           String acceptLanguage) {
        Views.OrganisationView view = organisations.create(callers.required(), idempotencyKey,
                mapper.draft(organisationCreate));
        meta.created(URI.create("/api/v1/organisations/" + view.organisation().id()))
                .etag(view.organisation().version());
        return mapper.organisation(view);
    }

    /** x-protection: public; members and staff see the full record. */
    @Override
    @PermitAll
    public Organisation getOrganisation(UUID orgId, String acceptLanguage) {
        Views.OrganisationView view = organisations.get(orgId, callers.optional());
        if (view.full()) {
            meta.etag(view.organisation().version());
        }
        return mapper.organisation(view);
    }

    /** x-protection: org-role OWNER. */
    @Override
    @Authenticated
    public Organisation updateOrganisation(UUID orgId, String ifMatch, OrganisationUpdate organisationUpdate,
                                           String acceptLanguage) {
        Views.OrganisationView view = organisations.update(orgId, callers.required(), ifMatch,
                mapper.changes(organisationUpdate));
        meta.etag(view.organisation().version());
        return mapper.organisation(view);
    }

    @Override
    @Authenticated
    public MembershipSummaryPage listMyOrganisations(String cursor, Integer limit, String acceptLanguage) {
        return mapper.membershipSummaryPage(organisations.listMine(callers.required(), cursor, limit));
    }
}
