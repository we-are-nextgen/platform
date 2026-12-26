package org.ngplatform.repo.domain;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WebhookSignatureTest {

    static final byte[] SECRET = "It's a Secret to Everybody".getBytes(StandardCharsets.UTF_8);
    static final byte[] BODY = "Hello, World!".getBytes(StandardCharsets.UTF_8);

    @Test
    void matchesGitHubsPublishedExample() {
        // the test vector from GitHub's "Validating webhook deliveries" documentation
        String expected = "sha256=757107ea0eb2509fc211221cce984b8a37570b6d7586c22c46f4379c8b043e17";
        assertEquals(expected, WebhookSignature.sign(SECRET, BODY));
        assertTrue(WebhookSignature.matches(SECRET, BODY, expected));
    }

    @Test
    void refusesAnotherSecretOrBody() {
        String signature = WebhookSignature.sign(SECRET, BODY);
        assertFalse(WebhookSignature.matches("another secret".getBytes(StandardCharsets.UTF_8), BODY, signature));
        assertFalse(WebhookSignature.matches(SECRET, "Hello, World?".getBytes(StandardCharsets.UTF_8), signature));
    }

    @Test
    void refusesMalformedHeaders() {
        String hex = WebhookSignature.sign(SECRET, BODY).substring("sha256=".length());
        assertFalse(WebhookSignature.matches(SECRET, BODY, null));
        assertFalse(WebhookSignature.matches(SECRET, BODY, hex));
        assertFalse(WebhookSignature.matches(SECRET, BODY, "sha1=" + hex));
        assertFalse(WebhookSignature.matches(SECRET, BODY, "sha256=not-hex"));
        assertFalse(WebhookSignature.matches(SECRET, BODY, "sha256=" + hex.substring(2)));
        assertFalse(WebhookSignature.matches(SECRET, BODY, "sha256="));
    }

    @Test
    void refusesWithoutSecretOrBody() {
        String signature = WebhookSignature.sign(SECRET, BODY);
        assertFalse(WebhookSignature.matches(new byte[0], BODY, signature));
        assertFalse(WebhookSignature.matches(SECRET, null, signature));
    }
}
