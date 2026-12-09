package org.ngplatform.profile.api;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.platform.security.RequiresAuthLevel;
import org.ngplatform.profile.api.generated.model.ConsentList;
import org.ngplatform.profile.api.generated.model.ConsentsUpdate;
import org.ngplatform.profile.api.generated.model.Me;
import org.ngplatform.profile.api.generated.model.MeUpdate;
import org.ngplatform.profile.api.generated.resources.MeResource;
import org.ngplatform.profile.application.MeService;
import org.ngplatform.profile.application.Views;

/** /api/v1/me (x-protection: signed-in; erase needs step-up). */
@Authenticated
public class MeResourceImpl implements MeResource {

    @Inject
    MeService me;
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
}
