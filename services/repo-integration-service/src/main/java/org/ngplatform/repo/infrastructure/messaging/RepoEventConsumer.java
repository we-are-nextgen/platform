package org.ngplatform.repo.infrastructure.messaging;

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
import org.ngplatform.repo.application.EventHandlers;
import org.ngplatform.repo.domain.ProjectRole;
import org.ngplatform.repo.domain.ProjectState;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Events from project- and profile-service (contracts/asyncapi.yaml), each handled once through the inbox. The
 * contribution events and PersonErased are bound when evidence fetching and erasure are built.
 */
@ApplicationScoped
public class RepoEventConsumer {

    public static final String PROJECT = "repo-project-events";
    public static final String PROFILE = "repo-profile-events";

    static final String STATE_CHANGED = EventTypes.type("project", "ProjectStateChanged");
    static final String MEMBER_ADDED = EventTypes.type("project", "ProjectMemberAdded");
    static final String MEMBER_REMOVED = EventTypes.type("project", "ProjectMemberRemoved");
    static final String ORGANISATION_CHANGED = EventTypes.type("profile", "OrganisationChanged");

    private static final Logger LOG = Logger.getLogger(RepoEventConsumer.class);

    private final Inbox inbox;
    private final ObjectMapper mapper;
    private final EventHandlers handlers;

    @Inject
    public RepoEventConsumer(@PlatformModule("repo") Inbox inbox, ObjectMapper mapper, EventHandlers handlers) {
        this.inbox = inbox;
        this.mapper = mapper;
        this.handlers = handlers;
    }

    @Incoming(PROJECT)
    @Blocking
    public void onProject(Object payload) {
        handle("repo.project", payload);
    }

    @Incoming(PROFILE)
    @Blocking
    public void onProfile(Object payload) {
        handle("repo.profile", payload);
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
                    ProjectState.valueOf(d.path("to").asText()),
                    e.time() == null ? OffsetDateTime.now() : e.time());
        } else if (MEMBER_ADDED.equals(type)) {
            handlers.memberAdded(id(d, "projectId"), optionalId(d, "organisationId"), id(d, "personId"),
                    ProjectRole.valueOf(d.path("role").asText()));
        } else if (MEMBER_REMOVED.equals(type)) {
            handlers.memberRemoved(id(d, "projectId"), id(d, "personId"));
        } else if (ORGANISATION_CHANGED.equals(type)) {
            handlers.organisationChanged(id(d, "organisationId"), d.path("status").asText());
        } else {
            LOG.debugf("Event type %s needs no action here", type);
        }
    }

    private static UUID id(JsonNode data, String field) {
        return UUID.fromString(data.path(field).asText());
    }

    private static UUID optionalId(JsonNode data, String field) {
        return data.hasNonNull(field) ? UUID.fromString(data.get(field).asText()) : null;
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
