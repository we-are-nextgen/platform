package org.ngplatform.profile.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.smallrye.common.annotation.Blocking;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.json.JsonObject;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.jboss.logging.Logger;
import org.ngplatform.platform.events.CloudEvent;
import org.ngplatform.platform.events.EventTypes;
import org.ngplatform.platform.events.Inbox;
import org.ngplatform.platform.events.PlatformModule;
import org.ngplatform.profile.application.TrustSafetyHandler;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Queue profile.trust-safety (LLD 6, 23.1): OrganisationVetted and SanctionApplied. Each event is handled
 * once through the inbox; an exception rejects the message, which goes to the dead letter queue.
 */
@ApplicationScoped
public class TrustSafetyConsumer {

    public static final String CHANNEL = "profile-trust-safety-events";
    public static final String CONSUMER = "profile.trust-safety";
    static final String ORGANISATION_VETTED = EventTypes.type("trust-safety", "OrganisationVetted");
    static final String SANCTION_APPLIED = EventTypes.type("trust-safety", "SanctionApplied");

    private static final Logger LOG = Logger.getLogger(TrustSafetyConsumer.class);

    private final Inbox inbox;
    private final ObjectMapper mapper;
    private final TrustSafetyHandler handler;

    @Inject
    public TrustSafetyConsumer(
                               @PlatformModule("profile") Inbox inbox,
                               ObjectMapper mapper, TrustSafetyHandler handler) {
        this.inbox = inbox;
        this.mapper = mapper;
        this.handler = handler;
    }

    @Incoming(CHANNEL)
    @Blocking
    public void onEvent(Object payload) {
        CloudEvent<JsonNode> event = inbox.read(asJson(payload), JsonNode.class);
        inbox.handleOnce(CONSUMER, event, e -> dispatch(e.type(), e.data()));
    }

    private void dispatch(String type, JsonNode data) {
        if (ORGANISATION_VETTED.equals(type)) {
            handler.organisationVetted(UUID.fromString(data.path("organisationId").asText()),
                    data.path("decision").asText());
        } else if (SANCTION_APPLIED.equals(type)) {
            handler.sanctionApplied(data.path("subjectType").asText(),
                    UUID.fromString(data.path("subjectId").asText()), data.path("type").asText());
        } else {
            LOG.debugf("Ignoring event type %s on %s", type, CONSUMER);
        }
    }

    private String asJson(Object payload) {
        if (payload instanceof String s) {
            return s;
        }
        if (payload instanceof byte[] bytes) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
        if (payload instanceof Buffer buffer) {
            return buffer.toString(StandardCharsets.UTF_8);
        }
        if (payload instanceof JsonObject json) {
            return json.encode();
        }
        try {
            return mapper.writeValueAsString(payload);
        } catch (Exception e) {
            throw new IllegalArgumentException("Unreadable message payload " + payload.getClass(), e);
        }
    }
}
