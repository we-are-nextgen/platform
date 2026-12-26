package org.ngplatform.repo.application.port;

import org.ngplatform.repo.domain.WebhookOutcome;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/** Stored GitHub deliveries (webhook_delivery, LLD 23.5). */
public interface WebhookDeliveries {

    /** Stores a delivery once. False when the delivery ID was stored before (a GitHub retry). */
    boolean store(String deliveryId, String event, String action, String payload, OffsetDateTime receivedAt);

    /** IDs of deliveries waiting to be processed and due by {@code now}, oldest first. */
    List<String> due(OffsetDateTime now, int limit);

    /** Locks a waiting delivery; empty when another process holds it or it is already processed. */
    Optional<Delivery> lock(String deliveryId);

    void finish(String deliveryId, WebhookOutcome outcome, OffsetDateTime at);

    /** Records a failed attempt; the delivery is tried again at {@code nextAttemptAt}. */
    void retryLater(String deliveryId, String error, OffsetDateTime nextAttemptAt);

    /** Drops the payloads of deliveries received before the time; the rows stay. Returns the count. */
    int dropPayloadsBefore(OffsetDateTime before);

    record Delivery(String deliveryId, String event, String action, String payload, int attempts) {
    }
}
