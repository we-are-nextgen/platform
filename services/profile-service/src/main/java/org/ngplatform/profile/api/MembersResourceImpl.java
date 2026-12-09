package org.ngplatform.profile.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.profile.api.generated.model.MemberInvite;
import org.ngplatform.profile.api.generated.model.Membership;
import org.ngplatform.profile.api.generated.model.MembershipPage;
import org.ngplatform.profile.api.generated.resources.MembersResource;
import org.ngplatform.profile.application.MemberService;

import java.net.URI;
import java.util.UUID;

/** Organisation members and invitations. Organisation roles are checked in MemberService. */
@Authenticated
public class MembersResourceImpl implements MembersResource {

    @Inject
    MemberService members;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;
    @Inject
    ResponseMeta meta;

    @Override
    public MembershipPage listMembers(UUID orgId, String cursor, Integer limit, String acceptLanguage) {
        return mapper.membershipPage(members.list(orgId, callers.required(), cursor, limit));
    }

    @Override
    public Membership inviteMember(UUID orgId, MemberInvite memberInvite, String acceptLanguage) {
        var invitation = members.invite(orgId, callers.required(), memberInvite.getPersonId(),
                memberInvite.getEmail(), mapper.role(memberInvite.getRole()));
        meta.created(URI.create("/api/v1/organisations/" + orgId + "/members"));
        return mapper.membership(invitation);
    }

    @Override
    public Response removeMember(UUID orgId, UUID personId, String acceptLanguage) {
        members.remove(orgId, callers.required(), personId);
        return Response.noContent().build();
    }

    @Override
    public Membership acceptInvitation(UUID membershipId, String acceptLanguage) {
        return mapper.membership(members.accept(callers.required(), membershipId));
    }

    @Override
    public Response declineInvitation(UUID membershipId, String acceptLanguage) {
        members.decline(callers.required(), membershipId);
        return Response.noContent().build();
    }
}
