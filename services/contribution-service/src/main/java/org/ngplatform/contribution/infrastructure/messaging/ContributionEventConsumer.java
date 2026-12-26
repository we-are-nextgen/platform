package org.ngplatform.contribution.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.smallrye.common.annotation.Blocking;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.json.JsonObject;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.jboss.logging.Logger;
import org.ngplatform.contribution.application.EventHandlers;
import org.ngplatform.contribution.domain.ProjectRole;
import org.ngplatform.contribution.domain.ProjectState;
import org.ngplatform.platform.events.CloudEvent;
import org.ngplatform.platform.events.EventTypes;
import org.ngplatform.platform.events.Inbox;
import org.ngplatform.platform.events.PlatformModule;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Queues of contracts/asyncapi.yaml (LLD 6, 23.3). So far contribution.project, which keeps the project read
 * model; the other queues come with their read models. Each event is handled once through the inbox; an exception
 * rejects the message, which goes to the queue's dead letter queue.
 */
@ApplicationScoped
public class ContributionEventConsumer {

    public static final String PROJECT = "contribution-project-events";

    static final String STATE_CHANGED = EventTypes.type("project", "ProjectStateChanged");
    static final String MEMBER_ADDED = EventTypes.type("project", "ProjectMemberAdded");
    static final String MEMBER_REMOVED = EventTypes.type("project", "ProjectMemberRemoved");

    private static final Logger LOG = Logger.getLogger(ContributionEventConsumer.class);

    private final Inbox inbox;
    private final ObjectMapper mapper;
    private final EventHandlers handlers;

    @Inject
    public ContributionEventConsumer(@PlatformModule("contribution") Inbox inbox, ObjectMapper mapper,
                                     EventHandlers handlers) {
        this.inbox = inbox;
        this.mapper = mapper;
        this.handlers = handlers;
    }

    @Incoming(PROJECT)
    @Blocking
    public void onProject(Object payload) {
        handle("contribution.project", payload);
    }

    private void handle(String consumer, Object payload) {
        CloudEvent<JsonNode> event = inbox.read(asJson(payload), JsonNode.class);
        inbox.handleOnce(consumer, event, this::dispatch);
    }

    private void dispatch(CloudEvent<JsonNode> e) {
        JsonNode d = e.data();
        String type = e.type();
        if (STATE_CHANGED.equals(type)) {
            handlers.projectStateChanged(id(d, "projectId"), optionalId(d, "organisationId"),
                    ProjectState.valueOf(d.path("to").asText()));
        } else if (MEMBER_ADDED.equals(type)) {
            handlers.memberAdded(id(d, "projectId"), id(d, "personId"), ProjectRole.valueOf(d.path("role").asText()));
        } else if (MEMBER_REMOVED.equals(type)) {
            handlers.memberRemoved(id(d, "projectId"), id(d, "personId"));
        } else {
            LOG.debugf("Ignoring event type %s", type);
        }
    }

    private static UUID id(JsonNode data, String field) {
        return UUID.fromString(data.path(field).asText());
    }

    private static UUID optionalId(JsonNode data, String field) {
        JsonNode v = data.path(field);
        return v.isMissingNode() || v.isNull() ? null : UUID.fromString(v.asText());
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
            throw new IllegalArgumentException("Unreadable message payload", e);
        }
    }
}
