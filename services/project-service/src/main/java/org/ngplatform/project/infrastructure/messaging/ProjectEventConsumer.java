package org.ngplatform.project.infrastructure.messaging;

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
import org.ngplatform.project.application.EventHandlers;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * The four queues of contracts/asyncapi.yaml (LLD 6, 23.2): project.reward, project.profile,
 * project.trust-safety and project.contribution. Each event is handled once through the inbox; an exception
 * rejects the message, which goes to the queue's dead letter queue.
 */
@ApplicationScoped
public class ProjectEventConsumer {

    public static final String REWARD = "project-reward-events";
    public static final String PROFILE = "project-profile-events";
    public static final String TRUST_SAFETY = "project-trust-safety-events";
    public static final String CONTRIBUTION = "project-contribution-events";

    static final String REWARD_COMMITTED = EventTypes.type("reward", "RewardCommitted");
    static final String REWARD_WITHDRAWN = EventTypes.type("reward", "RewardCommitmentWithdrawn");
    static final String ORGANISATION_CHANGED = EventTypes.type("profile", "OrganisationChanged");
    static final String MEMBERSHIP_CHANGED = EventTypes.type("profile", "MembershipChanged");
    static final String SANCTION_APPLIED = EventTypes.type("trust-safety", "SanctionApplied");
    static final String SANCTION_LIFTED = EventTypes.type("trust-safety", "SanctionLifted");
    static final String PERSON_ERASED = EventTypes.type("profile", "PersonErased");
    static final String CONTRIBUTION_SUBMITTED = EventTypes.type("contribution", "ContributionSubmitted");
    static final String CONTRIBUTION_ATTESTED = EventTypes.type("contribution", "ContributionAttested");

    private static final Logger LOG = Logger.getLogger(ProjectEventConsumer.class);

    private final Inbox inbox;
    private final ObjectMapper mapper;
    private final EventHandlers handlers;

    @Inject
    public ProjectEventConsumer(@PlatformModule("project") Inbox inbox, ObjectMapper mapper, EventHandlers handlers) {
        this.inbox = inbox;
        this.mapper = mapper;
        this.handlers = handlers;
    }

    @Incoming(REWARD)
    @Blocking
    public void onReward(Object payload) {
        handle("project.reward", payload);
    }

    @Incoming(PROFILE)
    @Blocking
    public void onProfile(Object payload) {
        handle("project.profile", payload);
    }

    @Incoming(TRUST_SAFETY)
    @Blocking
    public void onTrustSafety(Object payload) {
        handle("project.trust-safety", payload);
    }

    @Incoming(CONTRIBUTION)
    @Blocking
    public void onContribution(Object payload) {
        handle("project.contribution", payload);
    }

    private void handle(String consumer, Object payload) {
        CloudEvent<JsonNode> event = inbox.read(asJson(payload), JsonNode.class);
        inbox.handleOnce(consumer, event, e -> dispatch(e, consumer));
    }

    private void dispatch(CloudEvent<JsonNode> e, String consumer) {
        JsonNode d = e.data();
        String type = e.type();
        if (REWARD_COMMITTED.equals(type)) {
            handlers.rewardCommitted(id(d, "projectId"), id(d, "rewardOfferId"));
        } else if (REWARD_WITHDRAWN.equals(type)) {
            handlers.rewardCommitmentWithdrawn(id(d, "projectId"), id(d, "rewardOfferId"));
        } else if (ORGANISATION_CHANGED.equals(type)) {
            handlers.organisationChanged(id(d, "organisationId"), d.path("name").asText(), d.path("status").asText());
        } else if (MEMBERSHIP_CHANGED.equals(type)) {
            // Organisation roles reach this service through the person context (60-second cache, LLD 4);
            // nothing is stored here. Kept as a consumed event so the queue binding matches the contract.
            LOG.debugf("MembershipChanged for organisation %s", d.path("organisationId").asText());
        } else if (SANCTION_APPLIED.equals(type)) {
            handlers.sanctionApplied(d.path("subjectType").asText(), id(d, "subjectId"), d.path("type").asText(),
                    d.path("reason").asText(null));
        } else if (SANCTION_LIFTED.equals(type)) {
            handlers.sanctionLifted(d.path("subjectType").asText(), id(d, "subjectId"), d.path("type").asText());
        } else if (PERSON_ERASED.equals(type)) {
            handlers.personErased(id(d, "personId"));
        } else if (CONTRIBUTION_SUBMITTED.equals(type) || CONTRIBUTION_ATTESTED.equals(type)) {
            handlers.activity(id(d, "projectId"), e.time() == null ? OffsetDateTime.now() : e.time());
        } else {
            LOG.debugf("Ignoring event type %s on %s", type, consumer);
        }
    }

    private static UUID id(JsonNode data, String field) {
        return UUID.fromString(data.path(field).asText());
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
        } catch (Exception ex) {
            throw new IllegalArgumentException("Unreadable message payload " + payload.getClass(), ex);
        }
    }
}
