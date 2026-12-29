package org.ngplatform.reward.infrastructure.crypto;

import io.quarkus.runtime.Startup;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.ngplatform.reward.application.RewardConfig;
import org.ngplatform.reward.application.port.CodeCipher;
import org.ngplatform.reward.domain.EncryptedCode;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Envelope encryption of reward codes with AES-256-GCM (decided on #45). Each code gets its own random data key; the
 * data key is wrapped by the key-encryption key from configuration (reward.codes.kek, an environment variable in
 * production) and stored next to the code with the key's ID. A Vault-backed adapter replaces this one later without
 * changing stored codes' format. Start-up fails without a valid 256-bit key.
 * <p>
 * The code's ID is the associated data of both encryptions, so a value or key cannot be moved to another row. The
 * fingerprint is an HMAC-SHA256 of pool and value with a key derived from the current key-encryption key; it finds
 * duplicates in a pool without storing a readable value.
 */
@Startup
@Singleton
public class AesGcmCodeCipher implements CodeCipher {

    private static final String AES_GCM = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int KEY_BYTES = 32;

    private final SecureRandom random = new SecureRandom();
    private final String currentId;
    private final Map<String, SecretKey> keks = new HashMap<>();
    private final SecretKey fingerprintKey;

    @Inject
    public AesGcmCodeCipher(RewardConfig config) {
        this.currentId = requireId(config.codes().kekId());
        keks.put(currentId, key(config.codes().kek(), "reward.codes.kek"));
        config.codes().previousKeks().ifPresent(list -> {
            for (String entry : list.split(",")) {
                String[] parts = entry.trim().split("=", 2);
                if (parts.length != 2) {
                    throw new IllegalStateException("reward.codes.previous-keks: use id=base64,id=base64");
                }
                keks.putIfAbsent(requireId(parts[0]), key(parts[1], "reward.codes.previous-keks"));
            }
        });
        this.fingerprintKey = derive(keks.get(currentId), "reward-code-fingerprint-v1");
    }

    @Override
    public EncryptedCode encrypt(UUID codeId, UUID poolId, String value) {
        byte[] dek = new byte[KEY_BYTES];
        random.nextBytes(dek);
        try {
            SecretKey dataKey = new SecretKeySpec(dek, "AES");
            byte[] ciphertext = seal(dataKey, value.getBytes(StandardCharsets.UTF_8), aad(codeId, null));
            byte[] wrapped = seal(keks.get(currentId), dek, aad(codeId, currentId));
            return new EncryptedCode(ciphertext, wrapped, currentId, fingerprint(poolId, value));
        } finally {
            Arrays.fill(dek, (byte) 0);
        }
    }

    @Override
    public String decrypt(UUID codeId, EncryptedCode code) {
        SecretKey kek = keks.get(code.keyId());
        if (kek == null) {
            throw new IllegalStateException("No key-encryption key " + code.keyId() + " is configured");
        }
        byte[] dek = open(kek, code.wrappedKey(), aad(codeId, code.keyId()));
        try {
            return new String(open(new SecretKeySpec(dek, "AES"), code.ciphertext(), aad(codeId, null)),
                    StandardCharsets.UTF_8);
        } finally {
            Arrays.fill(dek, (byte) 0);
        }
    }

    private byte[] fingerprint(UUID poolId, String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(fingerprintKey);
            mac.update(poolId.toString().getBytes(StandardCharsets.UTF_8));
            mac.update((byte) 0);
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is not available", e);
        }
    }

    /** IV followed by ciphertext and tag. */
    private byte[] seal(SecretKey key, byte[] plain, byte[] aad) {
        byte[] iv = new byte[IV_BYTES];
        random.nextBytes(iv);
        try {
            Cipher c = Cipher.getInstance(AES_GCM);
            c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            c.updateAAD(aad);
            byte[] sealed = c.doFinal(plain);
            return ByteBuffer.allocate(IV_BYTES + sealed.length).put(iv).put(sealed).array();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Encryption failed", e);
        }
    }

    private static byte[] open(SecretKey key, byte[] sealed, byte[] aad) {
        try {
            Cipher c = Cipher.getInstance(AES_GCM);
            c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES));
            c.updateAAD(aad);
            return c.doFinal(sealed, IV_BYTES, sealed.length - IV_BYTES);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("A stored code could not be decrypted", e);
        }
    }

    private static byte[] aad(UUID codeId, String keyId) {
        String s = keyId == null ? "code:" + codeId : "key:" + keyId + ":" + codeId;
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static SecretKey derive(SecretKey kek, String label) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(kek.getEncoded(), "HmacSHA256"));
            return new SecretKeySpec(mac.doFinal(label.getBytes(StandardCharsets.UTF_8)), "HmacSHA256");
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is not available", e);
        }
    }

    private static SecretKey key(String base64, String property) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(base64.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(property + " is not base64");
        }
        if (bytes.length != KEY_BYTES) {
            throw new IllegalStateException(property + " must be 32 bytes (AES-256)");
        }
        return new SecretKeySpec(bytes, "AES");
    }

    private static String requireId(String id) {
        if (id == null || id.isBlank() || id.contains(",") || id.contains("=")) {
            throw new IllegalStateException("A key-encryption key ID must be a plain name");
        }
        return id.trim();
    }
}
