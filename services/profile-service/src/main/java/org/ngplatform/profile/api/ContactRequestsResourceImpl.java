package org.ngplatform.profile.api;

import io.quarkus.security.Authenticated;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import org.ngplatform.platform.rest.ResponseMeta;
import org.ngplatform.profile.api.generated.model.ContactAccept;
import org.ngplatform.profile.api.generated.model.ContactDecline;
import org.ngplatform.profile.api.generated.model.ContactRequest;
import org.ngplatform.profile.api.generated.model.ContactRequestCreate;
import org.ngplatform.profile.api.generated.resources.ContactRequestsResource;
import org.ngplatform.profile.application.ContactService;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/** /api/v1/contact-requests/** (D16). The organisation role and party checks are in ContactService. */
@Authenticated
public class ContactRequestsResourceImpl implements ContactRequestsResource {

    @Inject
    ContactService contacts;
    @Inject
    Callers callers;
    @Inject
    ApiMapper mapper;
    @Inject
    ResponseMeta meta;

    @Override
    public ContactRequest createContactRequest(UUID idempotencyKey, ContactRequestCreate body, String acceptLanguage) {
        var view = contacts.create(callers.required(), idempotencyKey, body.getPersonId(), body.getOrganisationId(),
                body.getMessage());
        meta.created(URI.create("/api/v1/contact-requests/" + view.request().id()));
        return mapper.contactRequest(view);
    }

    @Override
    public ContactRequest getContactRequest(UUID contactRequestId, String acceptLanguage) {
        return mapper.contactRequest(contacts.get(callers.required(), contactRequestId));
    }

    @Override
    public ContactRequest acceptContactRequest(UUID contactRequestId, ContactAccept body, String acceptLanguage) {
        List<String> links = body.getLinks() == null ? List.of()
                : body.getLinks().stream().map(URI::toString).toList();
        meta.noStore();
        return mapper.contactRequest(contacts.accept(callers.required(), contactRequestId,
                Boolean.TRUE.equals(body.getShareEmail()), links));
    }

    @Override
    public ContactRequest declineContactRequest(UUID contactRequestId, ContactDecline body, String acceptLanguage) {
        return mapper.contactRequest(contacts.decline(callers.required(), contactRequestId));
    }

    @Override
    @RolesAllowed(Roles.CONTRIBUTOR)
    public ContactRequest withdrawContactRequest(UUID contactRequestId, String acceptLanguage) {
        return mapper.contactRequest(contacts.withdraw(callers.required(), contactRequestId));
    }
}
