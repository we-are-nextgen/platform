package org.ngplatform.reward.infrastructure.messaging;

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
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.reward.application.RewardLifecycle;
import org.ngplatform.reward.domain.RewardOffer;
import org.ngplatform.reward.domain.RewardType;
import org.ngplatform.reward.domain.WithdrawReason;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Queues of contracts/asyncapi.yaml (LLD 6, 23.6): reward.contribution, reward.trust-safety, reward.project and
 * reward.profile. Each event is handled once through the inbox, in its transaction; an exception rejects the message,
 * which goes to the queue's dead letter queue.
 */
@ApplicationScoped
public class RewardEventConsumer {

    public static final String CONTRIBUTION = "reward-contribution-events";
    public static final String TRUST_SAFETY = "reward-trust-safety-events";
    public static final String PROJECT = "reward-project-events";
    public static final String PROFILE = "reward-profile-events";

    static final String ATTESTED = EventTypes.type("contribution", "ContributionAttested");
    static final String REJECTED = EventTypes.type("contribution", "ContributionRejected");
    static final String DISPUTED = EventTypes.type("contribution", "ContributionDisputed");
    static final String DISPUTE_RESOLVED = EventTypes.type("contribution", "ContributionDisputeResolved");
    static final String WITHDRAWN = EventTypes.type("contribution", "ContributionWithdrawn");
    static final String IDENTITY_PASSED = EventTypes.type("trust-safety", "IdentityCheckPassed");
    static final String IDENTITY_FAILED = EventTypes.type("trust-safety", "IdentityCheckFailed");
    static final String CASE_RESOLVED = EventTypes.type("trust-safety", "CaseResolved");
    static final String STATE_CHANGED = EventTypes.type("project", "ProjectStateChanged");
    static final String OFFER_ADDED = EventTypes.type("project", "RewardOfferAdded");
    static final String OFFER_REMOVED = EventTypes.type("project", "RewardOfferRemoved");
    static final String MEMBER_ADDED = EventTypes.type("project", "ProjectMemberAdded");
    static final String MEMBER_REMOVED = EventTypes.type("project", "ProjectMemberRemoved");
    static final String PERSON_ERASED = EventTypes.type("profile", "PersonErased");

    private static final Logger LOG = Logger.getLogger(RewardEventConsumer.class);

    private final Inbox inbox;
    private final ObjectMapper mapper;
    private final RewardLifecycle lifecycle;

    @Inject
    public RewardEventConsumer(@PlatformModule("reward") Inbox inbox, ObjectMapper mapper,
                               RewardLifecycle lifecycle) {
        this.inbox = inbox;
        this.mapper = mapper;
        this.lifecycle = lifecycle;
    }

    @Incoming(CONTRIBUTION)
    @Blocking
    public void onContribution(Object payload) {
        handle("reward.contribution", payload);
    }

    @Incoming(TRUST_SAFETY)
    @Blocking
    public void onTrustSafety(Object payload) {
        handle("reward.trust-safety", payload);
    }

    @Incoming(PROJECT)
    @Blocking
    public void onProject(Object payload) {
        handle("reward.project", payload);
    }

    @Incoming(PROFILE)
    @Blocking
    public void onProfile(Object payload) {
        handle("reward.profile", payload);
    }

    private void handle(String consumer, Object payload) {
        CloudEvent<JsonNode> event = inbox.read(asJson(payload), JsonNode.class);
        inbox.handleOnce(consumer, event, this::dispatch);
    }

    private void dispatch(CloudEvent<JsonNode> e) {
        JsonNode d = e.data();
        String type = e.type();
        if (ATTESTED.equals(type)) {
            lifecycle.attested(id(d, "contributionId"), id(d, "contributorId"), id(d, "projectId"),
                    optionalId(d, "milestoneId"), d.path("level").asInt());
        } else if (REJECTED.equals(type)) {
            lifecycle.noLongerVerified(id(d, "contributionId"), WithdrawReason.CONTRIBUTION_REJECTED);
        } else if (WITHDRAWN.equals(type)) {
            lifecycle.noLongerVerified(id(d, "contributionId"), WithdrawReason.CONTRIBUTION_WITHDRAWN);
        } else if (DISPUTED.equals(type)) {
            lifecycle.disputed(id(d, "contributionId"));
        } else if (DISPUTE_RESOLVED.equals(type)) {
            lifecycle.disputeResolved(id(d, "contributionId"), d.path("status").asText());
        } else if (IDENTITY_PASSED.equals(type)) {
            lifecycle.identityPassed(id(d, "personId"), time(d, "checkedAt"));
        } else if (IDENTITY_FAILED.equals(type)) {
            lifecycle.identityFailed(id(d, "personId"), time(d, "checkedAt"));
        } else if (CASE_RESOLVED.equals(type)) {
            lifecycle.caseResolved(id(d, "caseId"), d.path("kind").asText(), d.path("subjectType").asText(),
                    id(d, "subjectId"), d.path("outcome").asText());
        } else if (STATE_CHANGED.equals(type)) {
            lifecycle.projectStateChanged(id(d, "projectId"), id(d, "organisationId"), d.path("to").asText(),
                    e.time() == null ? OffsetDateTime.now() : e.time());
        } else if (OFFER_ADDED.equals(type)) {
            lifecycle.offerAdded(new RewardOffer(id(d, "offerId"), id(d, "projectId"), id(d, "organisationId"),
                    optionalId(d, "milestoneId"), RewardType.valueOf(d.path("type").asText()),
                    id(d, "funderOrganisationId"), d.path("quantity").asInt(), false));
        } else if (OFFER_REMOVED.equals(type)) {
            lifecycle.offerRemoved(id(d, "offerId"));
        } else if (MEMBER_ADDED.equals(type)) {
            lifecycle.memberAdded(id(d, "projectId"), id(d, "personId"), d.path("role").asText());
        } else if (MEMBER_REMOVED.equals(type)) {
            lifecycle.memberRemoved(id(d, "projectId"), id(d, "personId"));
        } else if (PERSON_ERASED.equals(type)) {
            lifecycle.personErased(id(d, "personId"), Ids.newId());
        } else {
            LOG.debugf("Ignoring event type %s", type);
        }
    }

    private static UUID id(JsonNode data, String field) {
        return UUID.fromString(data.path(field).asText());
    }

    private static UUID optionalId(JsonNode data, String field) {
        return data.hasNonNull(field) ? UUID.fromString(data.get(field).asText()) : null;
    }

    private static OffsetDateTime time(JsonNode data, String field) {
        return data.hasNonNull(field) ? OffsetDateTime.parse(data.get(field).asText()) : OffsetDateTime.now();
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
            throw new IllegalArgumentException("Unreadable message payload", ex);
        }
    }
}
