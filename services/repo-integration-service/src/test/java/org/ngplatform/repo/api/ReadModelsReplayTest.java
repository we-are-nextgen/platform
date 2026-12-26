package org.ngplatform.repo.api;

import io.quarkus.hibernate.orm.PersistenceUnit;
import io.quarkus.test.junit.QuarkusTest;
import io.smallrye.reactive.messaging.memory.InMemoryConnector;
import jakarta.enterprise.inject.Any;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.ngplatform.repo.infrastructure.messaging.RepoEventConsumer;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Replays project and profile events, including duplicates and an event that arrives late. */
@QuarkusTest
class ReadModelsReplayTest {

    static final UUID ORG = UUID.randomUUID();

    @PersistenceUnit("repo")
    EntityManager em;

    @Inject
    @Any
    InMemoryConnector connector;

    @Test
    void projectMembersFollowTheirEvents() {
        UUID project = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        String added = member(UUID.randomUUID().toString(), "member-added", project, owner, "OWNER");
        send(RepoEventConsumer.PROJECT, added);
        send(RepoEventConsumer.PROJECT, added);
        send(RepoEventConsumer.PROJECT, member(UUID.randomUUID().toString(), "member-added", project, member,
                "MEMBER"));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals("MEMBER", role(project, member)));
        assertEquals("OWNER", role(project, owner));
        assertEquals(2L, count("select count(*) from repo.project_member where project_id = ?1", project));

        send(RepoEventConsumer.PROJECT, member(UUID.randomUUID().toString(), "member-added", project, member,
                "MAINTAINER"));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals("MAINTAINER", role(project, member)));

        send(RepoEventConsumer.PROJECT, TestSupport.event(UUID.randomUUID().toString(), "project-service",
                "platform.project.member-removed.v1", OffsetDateTime.now(),
                "{\"projectId\":\"%s\",\"personId\":\"%s\"}".formatted(project, member)));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertNull(role(project, member)));
        assertEquals("OWNER", role(project, owner));
    }

    @Test
    void aLateStateChangeDoesNotUndoANewerOne() {
        UUID project = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now();
        send(RepoEventConsumer.PROJECT, state(project, "IN_PROGRESS", "COMPLETED", now));
        send(RepoEventConsumer.PROJECT, state(project, "OPEN", "IN_PROGRESS", now.minusHours(1)));
        // the channel delivers in order: once a later marker is applied, both events above have been handled
        UUID marker = UUID.randomUUID();
        send(RepoEventConsumer.PROJECT, state(marker, "DRAFT", "OPEN", now));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals("OPEN", TestSupport.scalar(em,
                "select state from repo.project_ref where project_id = ?1", marker)));
        assertEquals("COMPLETED", TestSupport.scalar(em,
                "select state from repo.project_ref where project_id = ?1", project));
    }

    @Test
    void organisationStatusesAreKept() {
        UUID organisation = UUID.randomUUID();
        send(RepoEventConsumer.PROFILE, organisation(organisation, "PENDING_VETTING"));
        send(RepoEventConsumer.PROFILE, organisation(organisation, "VETTED"));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertEquals("VETTED", TestSupport.scalar(em,
                "select status from repo.organisation_ref where organisation_id = ?1", organisation)));
    }

    private void send(String channel, String event) {
        connector.source(channel).send(event);
    }

    private static String member(String eventId, String kind, UUID project, UUID person, String role) {
        return TestSupport.event(eventId, "project-service", "platform.project." + kind + ".v1", OffsetDateTime.now(),
                "{\"projectId\":\"%s\",\"organisationId\":\"%s\",\"personId\":\"%s\",\"role\":\"%s\"}"
                        .formatted(project, ORG, person, role));
    }

    private static String state(UUID project, String from, String to, OffsetDateTime at) {
        return TestSupport.event(UUID.randomUUID().toString(), "project-service", "platform.project.state-changed.v1",
                at, "{\"projectId\":\"%s\",\"organisationId\":\"%s\",\"from\":\"%s\",\"to\":\"%s\"}"
                        .formatted(project, ORG, from, to));
    }

    private static String organisation(UUID organisation, String status) {
        return TestSupport.event(UUID.randomUUID().toString(), "profile-service",
                "platform.profile.organisation-changed.v1", OffsetDateTime.now(),
                "{\"organisationId\":\"%s\",\"name\":\"Org\",\"type\":\"STARTUP\",\"status\":\"%s\"}"
                        .formatted(organisation, status));
    }

    private String role(UUID project, UUID person) {
        return (String) TestSupport.scalar(em,
                "select role from repo.project_member where project_id = ?1 and person_id = ?2", project, person);
    }

    private long count(String sql, UUID param) {
        Object v = param == null ? TestSupport.scalar(em, sql) : TestSupport.scalar(em, sql, param);
        return ((Number) v).longValue();
    }
}
