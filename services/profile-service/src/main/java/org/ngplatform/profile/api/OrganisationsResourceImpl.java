package org.ngplatform.profile.api;

import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.platform.security.RequiresAuthLevel;
import org.ngplatform.profile.api.generated.model.AccessLevelChange;
import org.ngplatform.profile.api.generated.model.AccessLevelGrant;
import org.ngplatform.profile.api.generated.model.AccessLevelGrantPage;
import org.ngplatform.profile.api.generated.model.MemberInvite;
import org.ngplatform.profile.api.generated.model.Membership;
import org.ngplatform.profile.api.generated.model.MembershipPage;
import org.ngplatform.profile.api.generated.model.Organisation;
import org.ngplatform.profile.api.generated.model.OrganisationCreate;
import org.ngplatform.profile.api.generated.model.OrganisationUpdate;
import org.ngplatform.profile.api.generated.resources.OrganisationsResource;
import org.ngplatform.profile.application.AccessLevelService;
import org.ngplatform.profile.application.MemberService;
import org.ngplatform.profile.application.OrganisationService;
import org.ngplatform.profile.application.Views;

import java.net.URI;
import java.util.UUID;

/** /api/v1/organisations/**: organisations, members and access levels. Org roles are checked in the use cases. */
public class OrganisationsResourceImpl implements OrganisationsResource {

    @Inject
    OrganisationService organisations;
    @Inject
    MemberService members;
    @Inject
    AccessLevelService accessLevels;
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
    public MembershipPage listMembers(UUID orgId, String cursor, Integer limit, String acceptLanguage) {
        return mapper.membershipPage(members.list(orgId, callers.required(), cursor, limit));
    }

    @Override
    @Authenticated
    public Membership inviteMember(UUID orgId, MemberInvite memberInvite, String acceptLanguage) {
        var invitation = members.invite(orgId, callers.required(), memberInvite.getPersonId(),
                memberInvite.getEmail(), mapper.role(memberInvite.getRole()));
        meta.created(URI.create("/api/v1/organisations/" + orgId + "/members"));
        return mapper.membership(invitation);
    }

    @Override
    @Authenticated
    public Response removeMember(UUID orgId, UUID personId, String acceptLanguage) {
        members.remove(orgId, callers.required(), personId);
        return Response.noContent().build();
    }

    /** x-protection: staff platform-admin, step-up (D17). */
    @Override
    @RolesAllowed(Roles.PLATFORM_ADMIN)
    @RequiresAuthLevel
    public AccessLevelGrant setAccessLevel(UUID orgId, AccessLevelChange change, String acceptLanguage) {
        return mapper.grant(accessLevels.grant(orgId, callers.required(), mapper.level(change.getLevel()),
                change.getReason(), change.getValidUntil()));
    }

    /** x-protection: org-role OWNER, also open to staff. */
    @Override
    @Authenticated
    public AccessLevelGrantPage listAccessLevelGrants(UUID orgId, String cursor, Integer limit,
                                                      String acceptLanguage) {
        return mapper.grantPage(accessLevels.history(orgId, callers.required(), cursor, limit));
    }
}
