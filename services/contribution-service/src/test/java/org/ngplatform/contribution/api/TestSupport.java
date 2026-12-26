package org.ngplatform.contribution.api;

import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.persistence.EntityManager;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Helpers shared by the API tests. */
final class TestSupport {

    private TestSupport() {
    }

    static long outboxCount(EntityManager em, String type, UUID subject) {
        return QuarkusTransaction.requiringNew().call(() -> em
                .createQuery("select count(o) from OutboxMessage o where o.type = :type and o.subject = :subject",
                        Long.class)
                .setParameter("type", type).setParameter("subject", subject.toString()).getSingleResult());
    }

    static long inboxCount(EntityManager em, String eventId) {
        return QuarkusTransaction.requiringNew().call(() -> em
                .createQuery("select count(i) from InboxMessage i where i.key.eventId = :id", Long.class)
                .setParameter("id", UUID.fromString(eventId)).getSingleResult());
    }

    /** A CloudEvents envelope as another service would publish it. */
    static String event(String id, String service, String type, String dataJson) {
        return """
                {"specversion":"1.0","id":"%s","source":"/platform/%s","type":"%s","time":"%s",
                 "datacontenttype":"application/json","data":%s}
                """.formatted(id, service, type, OffsetDateTime.now(), dataJson);
    }

    static String stateChanged(UUID project, UUID organisation, String from, String to) {
        return event(UUID.randomUUID().toString(), "project-service", "platform.project.state-changed.v1", """
                {"projectId":"%s","organisationId":"%s","from":"%s","to":"%s","changedBy":"%s"}"""
                .formatted(project, organisation, from, to, UUID.randomUUID()));
    }

    static String memberAdded(String eventId, UUID project, UUID organisation, UUID person, String role) {
        return event(eventId, "project-service", "platform.project.member-added.v1", """
                {"projectId":"%s","organisationId":"%s","personId":"%s","role":"%s"}"""
                .formatted(project, organisation, person, role));
    }

    static String memberRemoved(UUID project, UUID person) {
        return event(UUID.randomUUID().toString(), "project-service", "platform.project.member-removed.v1", """
                {"projectId":"%s","personId":"%s","reason":"Removed by the owner"}""".formatted(project, person));
    }

    static Map<String, Object> newContribution(UUID project, String title) {
        return Map.of("projectId", project.toString(), "type", "CODE", "title", title,
                "scope", "Implemented the keyboard navigation of the checkout form",
                "skillIds", List.of(UUID.randomUUID().toString()));
    }

    /** Runs a statement in its own transaction (test set-up only). */
    static void sql(EntityManager em, String statement, Object... params) {
        QuarkusTransaction.requiringNew().run(() -> {
            var q = em.createNativeQuery(statement);
            for (int i = 0; i < params.length; i++) {
                q.setParameter(i + 1, params[i]);
            }
            q.executeUpdate();
        });
    }
}
