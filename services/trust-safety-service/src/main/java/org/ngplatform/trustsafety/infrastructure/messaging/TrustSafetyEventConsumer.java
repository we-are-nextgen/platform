package org.ngplatform.trustsafety.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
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
import org.ngplatform.trustsafety.application.EventHandlers;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Queues of contracts/asyncapi.yaml: trust-safety.profile, trust-safety.contribution and trust-safety.reward. Each
 * event is handled once through the inbox, in its transaction; an exception rejects the message to the dead letter
 * queue.
 */
@ApplicationScoped
public class TrustSafetyEventConsumer {

    public static final String PROFILE = "trust-safety-profile-events";
    public static final String CONTRIBUTION = "trust-safety-contribution-events";
    public static final String REWARD = "trust-safety-reward-events";

    static final String ORGANISATION_REGISTERED = EventTypes.type("profile", "OrganisationRegistered");
    static final String PERSON_ERASED = EventTypes.type("profile", "PersonErased");
    static final String DISPUTED = EventTypes.type("contribution", "ContributionDisputed");
    static final String FLAG_RAISED = EventTypes.type("contribution", "IntegrityFlagRaised");
    static final String REWARD_HELD = EventTypes.type("reward", "RewardHeld");
    static final String PROBLEM_REPORTED = EventTypes.type("reward", "RewardProblemReported");

    private static final Logger LOG = Logger.getLogger(TrustSafetyEventConsumer.class);

    private final Inbox inbox;
    private final EventHandlers handlers;

    @Inject
    public TrustSafetyEventConsumer(@PlatformModule("trust-safety") Inbox inbox, EventHandlers handlers) {
        this.inbox = inbox;
        this.handlers = handlers;
    }

    @Incoming(PROFILE)
    @Blocking
    public void onProfile(Object payload) {
        handle("trust-safety.profile", payload);
    }

    @Incoming(CONTRIBUTION)
    @Blocking
    public void onContribution(Object payload) {
        handle("trust-safety.contribution", payload);
    }

    @Incoming(REWARD)
    @Blocking
    public void onReward(Object payload) {
        handle("trust-safety.reward", payload);
    }

    private void handle(String consumer, Object payload) {
        CloudEvent<JsonNode> event = inbox.read(asJson(payload), JsonNode.class);
        inbox.handleOnce(consumer, event, this::dispatch);
    }

    private void dispatch(CloudEvent<JsonNode> e) {
        JsonNode d = e.data();
        String type = e.type();
        if (ORGANISATION_REGISTERED.equals(type)) {
            handlers.organisationRegistered(id(d, "organisationId"), text(d, "name"), text(d, "type"),
                    text(d, "country"), text(d, "website"), id(d, "registeredBy"));
        } else if (PERSON_ERASED.equals(type)) {
            handlers.personErased(id(d, "personId"));
        } else if (DISPUTED.equals(type)) {
            handlers.contributionDisputed(id(d, "contributionId"), id(d, "contributorId"), id(d, "projectId"),
                    id(d, "disputeId"), id(d, "raisedBy"));
        } else if (FLAG_RAISED.equals(type)) {
            handlers.integrityFlagRaised(id(d, "flagId"), id(d, "contributionId"), id(d, "contributorId"),
                    text(d, "kind"), id(d, "verifierId"));
        } else if (REWARD_HELD.equals(type)) {
            List<String> reasons = new ArrayList<>();
            d.path("reasons").forEach(r -> reasons.add(r.asText()));
            handlers.rewardHeld(id(d, "contributorId"), reasons);
        } else if (PROBLEM_REPORTED.equals(type)) {
            handlers.rewardProblemReported(id(d, "rewardId"), id(d, "contributorId"),
                    id(d, "funderOrganisationId"), text(d, "reason"));
        } else {
            LOG.debugf("Ignoring event type %s", type);
        }
    }

    private static UUID id(JsonNode d, String field) {
        JsonNode v = d.get(field);
        return v == null || v.isNull() ? null : UUID.fromString(v.asText());
    }

    private static String text(JsonNode d, String field) {
        JsonNode v = d.get(field);
        return v == null || v.isNull() ? null : v.asText();
    }

    private static String asJson(Object payload) {
        if (payload instanceof String s) {
            return s;
        }
        if (payload instanceof byte[] b) {
            return new String(b, StandardCharsets.UTF_8);
        }
        if (payload instanceof Buffer b) {
            return b.toString(StandardCharsets.UTF_8);
        }
        if (payload instanceof JsonObject j) {
            return j.encode();
        }
        return payload.toString();
    }
}
