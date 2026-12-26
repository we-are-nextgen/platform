package org.ngplatform.repo.infrastructure.github;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.ngplatform.repo.api.PemKeys;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GitHubAppJwtTest {

    static KeyPair keys;
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-26T12:00:00Z"), ZoneOffset.UTC);

    @BeforeAll
    static void keys() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keys = generator.generateKeyPair();
    }

    @Test
    void readsThePkcs1KeyGitHubHandsOut() {
        String pem = PemKeys.pem("RSA PRIVATE KEY", PemKeys.pkcs1(keys.getPrivate().getEncoded()));
        assertArrayEquals(keys.getPrivate().getEncoded(), GitHubAppJwt.privateKey(pem).getEncoded());
    }

    @Test
    void readsPkcs8AndEscapedLineBreaks() {
        String pem = PemKeys.pem("PRIVATE KEY", keys.getPrivate().getEncoded()).replace("\n", "\\n");
        assertArrayEquals(keys.getPrivate().getEncoded(), GitHubAppJwt.privateKey(pem).getEncoded());
    }

    @Test
    void aBadKeyNeverAppearsInTheError() {
        String secretLooking = "-----BEGIN RSA PRIVATE KEY-----\nTUlJc2VjcmV0\n-----END RSA PRIVATE KEY-----";
        var e = assertThrows(IllegalStateException.class, () -> GitHubAppJwt.privateKey(secretLooking));
        assertFalse(e.getMessage().contains("TUlJ"));
        assertThrows(IllegalStateException.class, () -> GitHubAppJwt.privateKey("not a key"));
        assertThrows(IllegalStateException.class, () -> GitHubAppJwt.privateKey(" "));
    }

    @Test
    void theJwtIsSignedAndLivesNineMinutes() throws Exception {
        String jwt = new GitHubAppJwt("4242", keys.getPrivate(), CLOCK).create();
        String[] parts = jwt.split("\\.");
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initVerify(keys.getPublic());
        signature.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        assertTrue(signature.verify(Base64.getUrlDecoder().decode(parts[2])));
        long now = CLOCK.instant().getEpochSecond();
        assertEquals("{\"alg\":\"RS256\",\"typ\":\"JWT\"}", decode(parts[0]));
        assertEquals("{\"iat\":%d,\"exp\":%d,\"iss\":\"4242\"}".formatted(now - 60, now + 540), decode(parts[1]));
    }

    @Test
    void anAppIdThatCouldBreakTheTokenIsRefused() {
        assertThrows(IllegalStateException.class, () -> new GitHubAppJwt("42\",\"x", keys.getPrivate(), CLOCK));
        assertThrows(IllegalStateException.class, () -> new GitHubAppJwt(null, keys.getPrivate(), CLOCK));
    }

    private static String decode(String part) {
        return new String(Base64.getUrlDecoder().decode(part), StandardCharsets.UTF_8);
    }
}
