package org.ngplatform.profile.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.platform.security.RequiresAuthLevel;
import org.ngplatform.profile.api.generated.model.BlockPage;
import org.ngplatform.profile.api.generated.model.ConsentList;
import org.ngplatform.profile.api.generated.model.ConsentsUpdate;
import org.ngplatform.profile.api.generated.model.ContactRequestPage;
import org.ngplatform.profile.api.generated.model.ContactStatus;
import org.ngplatform.profile.api.generated.model.Me;
import org.ngplatform.profile.api.generated.model.MeUpdate;
import org.ngplatform.profile.api.generated.model.Membership;
import org.ngplatform.profile.api.generated.model.MembershipSummaryPage;
import org.ngplatform.profile.api.generated.resources.MeResource;
import org.ngplatform.profile.application.ContactService;
import org.ngplatform.profile.application.MeService;
import org.ngplatform.profile.application.MemberService;
import org.ngplatform.profile.application.OrganisationService;
import org.ngplatform.profile.application.Views;
import org.ngplatform.profile.application.port.ContactRequestRepository.Direction;

import java.util.Locale;
import java.util.UUID;

/** /api/v1/me/** (x-protection: signed-in; erase needs step-up). */
@Authenticated
public class MeResourceImpl implements MeResource {

    @Inject
    MeService me;
    @Inject
    OrganisationService organisations;
    @Inject
    MemberService members;
    @Inject
    ContactService contacts;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;
    @Inject
    ResponseMeta meta;

    @Override
    public Me getMe(String acceptLanguage) {
        Views.MeView view = me.getOrRegister(callers.required());
        meta.etag(view.person().version());
        return mapper.me(view);
    }

    @Override
    public Me updateMe(String ifMatch, MeUpdate meUpdate, String acceptLanguage) {
        Views.MeView view = me.update(callers.required(), ifMatch, mapper.update(meUpdate));
        meta.etag(view.person().version());
        return mapper.me(view);
    }

    @Override
    public ConsentList updateConsents(ConsentsUpdate consentsUpdate, String acceptLanguage) {
        return mapper.consentList(me.updateConsents(callers.required(), mapper.consentDecisions(consentsUpdate)));
    }

    @Override
    @RequiresAuthLevel
    public Response eraseMe(String acceptLanguage) {
        me.erase(callers.required());
        return Response.accepted().build();
    }

    @Override
    public MembershipSummaryPage listMyOrganisations(String cursor, Integer limit, String acceptLanguage) {
        return mapper.membershipSummaryPage(organisations.listMine(callers.required(), cursor, limit));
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

    @Override
    public ContactRequestPage listMyContactRequests(String direction, ContactStatus status, String cursor,
                                                    Integer limit, String acceptLanguage) {
        Direction d = direction == null ? null : Direction.valueOf(direction.toUpperCase(Locale.ROOT));
        return mapper.contactRequestPage(contacts.listMine(callers.required(), d,
                status == null ? null : org.ngplatform.profile.domain.ContactStatus.valueOf(status.name()),
                cursor, limit));
    }

    @Override
    public BlockPage listMyBlocks(String cursor, Integer limit, String acceptLanguage) {
        return mapper.blockPage(contacts.listBlocks(callers.required(), cursor, limit));
    }
}
