package org.ngplatform.repo.infrastructure.github;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;

/**
 * The GitHub App's own JWT (RS256), used only to mint installation tokens. It lives 9 minutes (GitHub allows 10)
 * and is issued 60 seconds in the past against clock drift, as GitHub recommends. Built with the JDK alone.
 */
public final class GitHubAppJwt {

    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final String HEADER = B64.encodeToString("{\"alg\":\"RS256\",\"typ\":\"JWT\"}"
            .getBytes(StandardCharsets.UTF_8));
    private static final long BACKDATE_SECONDS = 60;
    private static final long LIFETIME_SECONDS = 540;

    private final String appId;
    private final PrivateKey key;
    private final Clock clock;

    public GitHubAppJwt(String appId, PrivateKey key, Clock clock) {
        if (appId == null || !appId.matches("[A-Za-z0-9.]+")) {
            throw new IllegalStateException("repo.github.app-id is not a GitHub App ID");
        }
        this.appId = appId;
        this.key = key;
        this.clock = clock;
    }

    public String create() {
        long now = Instant.now(clock).getEpochSecond();
        String payload = B64.encodeToString("{\"iat\":%d,\"exp\":%d,\"iss\":\"%s\"}"
                .formatted(now - BACKDATE_SECONDS, now + LIFETIME_SECONDS, appId).getBytes(StandardCharsets.UTF_8));
        String signingInput = HEADER + "." + payload;
        try {
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(key);
            signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
            return signingInput + "." + B64.encodeToString(signature.sign());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not sign the GitHub App JWT", e);
        }
    }

    /**
     * Reads the App's private key from PEM. GitHub hands out PKCS#1 keys ({@code BEGIN RSA PRIVATE KEY}); PKCS#8
     * ({@code BEGIN PRIVATE KEY}) is accepted too. Escaped line breaks ({@code \n}) from environment variables are
     * understood. The key's text is never part of an error message.
     */
    public static PrivateKey privateKey(String pem) {
        if (pem == null || pem.isBlank()) {
            throw new IllegalStateException("repo.github.private-key is not set");
        }
        String text = pem.replace("\\n", "\n");
        boolean pkcs1 = text.contains("-----BEGIN RSA PRIVATE KEY-----");
        if (!pkcs1 && !text.contains("-----BEGIN PRIVATE KEY-----")) {
            throw new IllegalStateException("repo.github.private-key is not a PEM RSA private key");
        }
        String body = text.replaceAll("-----(BEGIN|END) (RSA )?PRIVATE KEY-----", "").replaceAll("\\s", "");
        try {
            byte[] der = Base64.getDecoder().decode(body);
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(pkcs1 ? pkcs8(der) : der));
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            throw new IllegalStateException("repo.github.private-key cannot be read as an RSA private key");
        }
    }

    /** Wraps a PKCS#1 RSAPrivateKey in a PKCS#8 PrivateKeyInfo, which the JDK reads. */
    static byte[] pkcs8(byte[] pkcs1) {
        byte[] version = {0x02, 0x01, 0x00};
        // AlgorithmIdentifier: rsaEncryption (1.2.840.113549.1.1.1) with NULL parameters
        byte[] algorithm = {0x30, 0x0d, 0x06, 0x09, 0x2a, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xf7, 0x0d, 0x01,
                0x01, 0x01, 0x05, 0x00};
        byte[] octets = der(0x04, pkcs1);
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        content.writeBytes(version);
        content.writeBytes(algorithm);
        content.writeBytes(octets);
        return der(0x30, content.toByteArray());
    }

    private static byte[] der(int tag, byte[] value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(tag);
        int length = value.length;
        if (length < 0x80) {
            out.write(length);
        } else if (length <= 0xff) {
            out.write(0x81);
            out.write(length);
        } else if (length <= 0xffff) {
            out.write(0x82);
            out.write(length >> 8);
            out.write(length & 0xff);
        } else {
            out.write(0x83);
            out.write(length >> 16);
            out.write((length >> 8) & 0xff);
            out.write(length & 0xff);
        }
        out.writeBytes(value);
        return out.toByteArray();
    }
}
