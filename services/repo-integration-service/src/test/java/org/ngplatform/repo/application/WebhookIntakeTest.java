package org.ngplatform.repo.application;

import org.junit.jupiter.api.Test;
import org.ngplatform.platform.errors.PlatformException;
import org.ngplatform.repo.application.port.WebhookDeliveries;
import org.ngplatform.repo.domain.WebhookOutcome;
import org.ngplatform.repo.domain.WebhookSignature;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WebhookIntakeTest {

    static final String SECRET = "a-secret-of-sufficient-length";
    static final byte[] BODY = "{\"action\":\"created\"}".getBytes(StandardCharsets.UTF_8);

    final Stored stored = new Stored();
    final WebhookIntake intake = new WebhookIntake(stored, SECRET, Clock.systemUTC());

    @Test
    void storesASignedDeliveryOnce() {
        String signature = WebhookSignature.sign(SECRET.getBytes(StandardCharsets.UTF_8), BODY);
        assertTrue(intake.receive("installation", "d-1", signature, BODY, "created"));
        assertFalse(intake.receive("installation", "d-1", signature, BODY, "created"));
        assertEquals(1, stored.rows.size());
        assertEquals("{\"action\":\"created\"}", stored.rows.get("d-1"));
    }

    @Test
    void refusesABadSignatureBeforeStoringAnything() {
        var e = assertThrows(PlatformException.class,
                () -> intake.receive("installation", "d-2", "sha256=00", BODY, "created"));
        assertEquals("WEBHOOK_SIGNATURE_INVALID", e.code());
        assertEquals(401, e.status());
        assertTrue(stored.rows.isEmpty());
    }

    @Test
    void refusesAMissingDeliveryId() {
        String signature = WebhookSignature.sign(SECRET.getBytes(StandardCharsets.UTF_8), BODY);
        var e = assertThrows(PlatformException.class,
                () -> intake.receive("installation", " ", signature, BODY, "created"));
        assertEquals("VALIDATION_FAILED", e.code());
    }

    @Test
    void aShortOrMissingSecretStopsStartUp() {
        assertThrows(IllegalStateException.class, () -> new WebhookIntake(stored, "short", Clock.systemUTC()));
        assertThrows(IllegalStateException.class, () -> new WebhookIntake(stored, null, Clock.systemUTC()));
    }

    static final class Stored implements WebhookDeliveries {
        final Map<String, String> rows = new HashMap<>();

        @Override
        public boolean store(String deliveryId, String event, String action, String payload, OffsetDateTime at) {
            return rows.putIfAbsent(deliveryId, payload) == null;
        }

        @Override
        public List<String> due(OffsetDateTime now, int limit) {
            return List.copyOf(rows.keySet());
        }

        @Override
        public Optional<Delivery> lock(String deliveryId) {
            return Optional.empty();
        }

        @Override
        public void finish(String deliveryId, WebhookOutcome outcome, OffsetDateTime at) {
        }

        @Override
        public void retryLater(String deliveryId, String error, OffsetDateTime nextAttemptAt) {
        }

        @Override
        public int dropPayloadsBefore(OffsetDateTime before) {
            return 0;
        }
    }
}
