package org.ngplatform.repo.domain;

/** How a stored webhook delivery ended (LLD 23.5, webhook_delivery.outcome). */
public enum WebhookOutcome {
    /** Handled and applied. */
    PROCESSED,
    /** An event or action this service does not act on. */
    IGNORED,
    /** Failed on every attempt; kept for investigation. */
    FAILED
}
