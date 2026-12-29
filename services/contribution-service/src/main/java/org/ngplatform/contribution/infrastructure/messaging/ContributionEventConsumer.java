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
import org.ngplatform.contribution.application.DisputeService;
import org.ngplatform.contribution.application.EventHandlers;
import org.ngplatform.contribution.application.EvidenceVerification;
import org.ngplatform.contribution.domain.ProjectRole;
import org.ngplatform.contribution.domain.ProjectState;
import org.ngplatform.contribution.domain.RepositoryFact;
import org.ngplatform.platform.events.CloudEvent;
import org.ngplatform.platform.events.EventTypes;
import org.ngplatform.platform.events.Inbox;
import org.ngplatform.platform.events.PlatformModule;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Queues of contracts/asyncapi.yaml (LLD 6, 23.3): contribution.project, .repo, .profile, .skill, .trust-safety and
 * .reward. DisputeResolved joins the trust-safety queue with disputes. Each event is handled once through the
 * inbox; an exception rejects the message, which goes to the queue's dead letter queue.
 */
@ApplicationScoped
public class ContributionEventConsumer {

    public static final String PROJECT = "contribution-project-events";
    public static final String REPO = "contribution-repo-events";
    public static final String PROFILE = "contribution-profile-events";
    public static final String SKILL = "contribution-skill-events";
    public static final String TRUST_SAFETY = "contribution-trust-safety-events";
    public static final String REWARD = "contribution-reward-events";

    static final String STATE_CHANGED = EventTypes.type("project", "ProjectStateChanged");
    static final String MEMBER_ADDED = EventTypes.type("project", "ProjectMemberAdded");
    static final String MEMBER_REMOVED = EventTypes.type("project", "ProjectMemberRemoved");
    static final String EVIDENCE_FETCHED = EventTypes.type("repo", "RepositoryEvidenceFetched");
    static final String ORGANISATION_CHANGED = EventTypes.type("profile", "OrganisationChanged");
    static final String MEMBERSHIP_CHANGED = EventTypes.type("profile", "MembershipChanged");
    static final String CONSENT_CHANGED = EventTypes.type("profile", "ConsentChanged");
    static final String PERSON_ERASED = EventTypes.type("profile", "PersonErased");
    static final String SKILL_LEVEL_CHANGED = EventTypes.type("skill", "SkillLevelChanged");
    static final String SKILL_PUBLISHED = EventTypes.type("skill", "SkillPublished");
    static final String SKILL_RETIRED = EventTypes.type("skill", "SkillRetired");
    static final String SANCTION_APPLIED = EventTypes.type("trust-safety", "SanctionApplied");
    static final String SANCTION_LIFTED = EventTypes.type("trust-safety", "SanctionLifted");
    static final String DISPUTE_RESOLVED = EventTypes.type("trust-safety", "DisputeResolved");
    static final String REWARD_COMMITTED = EventTypes.type("reward", "RewardCommitted");
    static final String REWARD_WITHDRAWN = EventTypes.type("reward", "RewardCommitmentWithdrawn");
    static final String REWARD_DELIVERED = EventTypes.type("reward", "RewardDelivered");

    private static final Logger LOG = Logger.getLogger(ContributionEventConsumer.class);

    private final Inbox inbox;
    private final ObjectMapper mapper;
    private final EventHandlers handlers;
    private final EvidenceVerification evidence;
    private final DisputeService disputes;

    @Inject
    public ContributionEventConsumer(@PlatformModule("contribution") Inbox inbox, ObjectMapper mapper,
                                     EventHandlers handlers, EvidenceVerification evidence,
                                     DisputeService disputes) {
        this.inbox = inbox;
        this.mapper = mapper;
        this.handlers = handlers;
        this.evidence = evidence;
        this.disputes = disputes;
    }

    @Incoming(PROJECT)
    @Blocking
    public void onProject(Object payload) {
        handle("contribution.project", payload);
    }

    @Incoming(REPO)
    @Blocking
    public void onRepo(Object payload) {
        handle("contribution.repo", payload);
    }

    @Incoming(PROFILE)
    @Blocking
    public void onProfile(Object payload) {
        handle("contribution.profile", payload);
    }

    @Incoming(SKILL)
    @Blocking
    public void onSkill(Object payload) {
        handle("contribution.skill", payload);
    }

    @Incoming(TRUST_SAFETY)
    @Blocking
    public void onTrustSafety(Object payload) {
        handle("contribution.trust-safety", payload);
    }

    @Incoming(REWARD)
    @Blocking
    public void onReward(Object payload) {
        handle("contribution.reward", payload);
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
        } else if (EVIDENCE_FETCHED.equals(type)) {
            evidence.fetched(optionalId(d, "evidenceId"), id(d, "linkedRepositoryId"), d.path("externalId").asText(),
                    id(d, "projectId"), text(d, "unavailableReason"), new RepositoryFact(d.hasNonNull("authorAccountId") ? d.get("authorAccountId").asLong() : null,
                            text(d, "authorLogin"), text(d, "state"), text(d, "url"), time(d, "fetchedAt")));
        } else if (ORGANISATION_CHANGED.equals(type)) {
            handlers.organisationChanged(id(d, "organisationId"), text(d, "type"), d.path("status").asText());
        } else if (MEMBERSHIP_CHANGED.equals(type)) {
            handlers.membershipChanged(id(d, "organisationId"), id(d, "personId"), d.path("role").asText(),
                    d.path("status").asText());
        } else if (CONSENT_CHANGED.equals(type)) {
            handlers.consentChanged(id(d, "personId"), d.path("type").asText(), d.path("granted").asBoolean(),
                    time(d, "changedAt"));
        } else if (PERSON_ERASED.equals(type)) {
            handlers.personErased(id(d, "personId"));
        } else if (SKILL_LEVEL_CHANGED.equals(type)) {
            handlers.skillLevelChanged(id(d, "personId"), id(d, "skillId"), d.path("to").asText());
        } else if (SKILL_PUBLISHED.equals(type)) {
            handlers.skillPublished(id(d, "skillId"), d.path("taxonomyVersion").asInt());
        } else if (SKILL_RETIRED.equals(type)) {
            handlers.skillRetired(id(d, "skillId"), d.path("taxonomyVersion").asInt());
        } else if (SANCTION_APPLIED.equals(type)) {
            handlers.sanctionApplied(id(d, "sanctionId"), d.path("subjectType").asText(), id(d, "subjectId"),
                    d.path("type").asText(), time(d, "until"));
        } else if (SANCTION_LIFTED.equals(type)) {
            handlers.sanctionLifted(id(d, "sanctionId"), d.path("subjectType").asText(), id(d, "subjectId"),
                    d.path("type").asText());
        } else if (DISPUTE_RESOLVED.equals(type)) {
            disputes.resolved(id(d, "disputeId"), id(d, "caseId"), "UPHELD".equals(d.path("outcome").asText()));
        } else if (REWARD_COMMITTED.equals(type)) {
            handlers.rewardCommitted(id(d, "commitmentId"), id(d, "projectId"), optionalId(d, "rewardOfferId"),
                    id(d, "funderOrganisationId"));
        } else if (REWARD_WITHDRAWN.equals(type)) {
            handlers.rewardCommitmentWithdrawn(id(d, "commitmentId"));
        } else if (REWARD_DELIVERED.equals(type)) {
            handlers.rewardDelivered(id(d, "contributionId"));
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

    private static String text(JsonNode data, String field) {
        return data.hasNonNull(field) ? data.get(field).asText() : null;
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
