package org.ngplatform.skill.infrastructure.messaging;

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
import org.ngplatform.skill.application.LevelService;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Queues of contracts/asyncapi.yaml (LLD 6, 23.4): skill.contribution, skill.profile and skill.lab. Each event is
 * handled once through the inbox; an exception rejects the message, which goes to the queue's dead letter queue.
 * DomainPublished (learning-lab-service) is received but not used in wave 1: tracks are optional (decided on #39).
 */
@ApplicationScoped
public class SkillEventConsumer {

    public static final String CONTRIBUTION = "skill-contribution-events";
    public static final String PROFILE = "skill-profile-events";
    public static final String LAB = "skill-lab-events";

    static final String ATTESTED = EventTypes.type("contribution", "ContributionAttested");
    static final String REJECTED = EventTypes.type("contribution", "ContributionRejected");
    static final String WITHDRAWN = EventTypes.type("contribution", "ContributionWithdrawn");
    static final String DISPUTE_RESOLVED = EventTypes.type("contribution", "ContributionDisputeResolved");
    static final String FLAG_CLEARED = EventTypes.type("contribution", "IntegrityFlagCleared");
    static final String CONSENT_CHANGED = EventTypes.type("profile", "ConsentChanged");
    static final String PERSON_ERASED = EventTypes.type("profile", "PersonErased");

    private static final Logger LOG = Logger.getLogger(SkillEventConsumer.class);

    private final Inbox inbox;
    private final ObjectMapper mapper;
    private final LevelService levels;

    @Inject
    public SkillEventConsumer(@PlatformModule("skill") Inbox inbox, ObjectMapper mapper, LevelService levels) {
        this.inbox = inbox;
        this.mapper = mapper;
        this.levels = levels;
    }

    @Incoming(CONTRIBUTION)
    @Blocking
    public void onContribution(Object payload) {
        handle("skill.contribution", payload);
    }

    @Incoming(PROFILE)
    @Blocking
    public void onProfile(Object payload) {
        handle("skill.profile", payload);
    }

    @Incoming(LAB)
    @Blocking
    public void onLab(Object payload) {
        handle("skill.lab", payload);
    }

    private void handle(String consumer, Object payload) {
        CloudEvent<JsonNode> event = inbox.read(asJson(payload), JsonNode.class);
        inbox.handleOnce(consumer, event, this::dispatch);
    }

    private void dispatch(CloudEvent<JsonNode> e) {
        JsonNode d = e.data();
        String type = e.type();
        if (ATTESTED.equals(type)) {
            List<UUID> skills = new ArrayList<>();
            d.path("confirmedSkillIds").forEach(s -> skills.add(UUID.fromString(s.asText())));
            levels.attested(id(d, "contributionId"), id(d, "contributorId"), id(d, "verifierId"),
                    d.path("type").asText(), d.path("level").asInt(), skills, d.path("countsForSkills").asBoolean(),
                    time(d, "attestedAt"));
        } else if (REJECTED.equals(type) || WITHDRAWN.equals(type)) {
            levels.noLongerVerified(id(d, "contributionId"));
        } else if (DISPUTE_RESOLVED.equals(type)) {
            levels.disputeResolved(id(d, "contributionId"), d.path("outcome").asText(), d.path("status").asText());
        } else if (FLAG_CLEARED.equals(type)) {
            levels.flagCleared(id(d, "contributionId"));
        } else if (CONSENT_CHANGED.equals(type)) {
            levels.consentChanged(id(d, "personId"), d.path("type").asText(), d.path("granted").asBoolean(),
                    time(d, "changedAt"));
        } else if (PERSON_ERASED.equals(type)) {
            levels.personErased(id(d, "personId"), Ids.newId());
        } else {
            LOG.debugf("Ignoring event type %s", type);
        }
    }

    private static UUID id(JsonNode data, String field) {
        return UUID.fromString(data.path(field).asText());
    }

    private static OffsetDateTime time(JsonNode data, String field) {
        return data.hasNonNull(field) ? OffsetDateTime.parse(data.get(field).asText()) : null;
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
