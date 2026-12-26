package org.ngplatform.repo.api;

import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import org.ngplatform.repo.api.generated.resources.WebhooksResource;
import org.ngplatform.repo.application.WebhookIntake;

import java.util.Map;

/** POST /webhooks/github: x-protection webhook. No user token; the HMAC signature is the protection. */
public class WebhooksResourceImpl implements WebhooksResource {

    @Inject
    WebhookIntake intake;

    @Inject
    WebhookBody body;

    @Override
    @PermitAll
    public Response receiveGitHubWebhook(String event, String deliveryId, String signature,
                                         Map<String, Object> payload) {
        Object action = payload.get("action");
        intake.receive(event, deliveryId, signature, body.bytes(), action instanceof String a ? a : null);
        return Response.accepted().build();
    }
}
