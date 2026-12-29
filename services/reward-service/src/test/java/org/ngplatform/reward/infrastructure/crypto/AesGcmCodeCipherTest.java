package org.ngplatform.reward.infrastructure.crypto;

import org.junit.jupiter.api.Test;
import org.ngplatform.reward.application.RewardConfig;
import org.ngplatform.reward.domain.EncryptedCode;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AesGcmCodeCipherTest {

    static final String KEY_1 = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=";
    static final String KEY_2 = "HxweHRwbGhkYFxYVFBMSERAPDg0MCwoJCAcGBQQDAgE=";

    static RewardConfig config(String kek, String id, String previous) {
        return new RewardConfig() {
            public int minLevel() { return 2; }
            public int minimumUsableDays() { return 30; }
            public Duration fulfilAfter() { return Duration.ofDays(14); }
            public Duration expireAfter() { return Duration.ofDays(30); }
            public Upload upload() { return () -> 5000; }
            public Codes codes() {
                return new Codes() {
                    public String kek() { return kek; }
                    public String kekId() { return id; }
                    public Optional<String> previousKeks() { return Optional.ofNullable(previous); }
                };
            }
            public Jobs jobs() {
                return new Jobs() {
                    public String cron() { return "0 0 * * * ?"; }
                    public int batch() { return 500; }
                };
            }
        };
    }

    final AesGcmCodeCipher cipher = new AesGcmCodeCipher(config(KEY_1, "kek-1", null));

    @Test
    void roundTripWithoutTheReadableValueInStorage() {
        UUID code = UUID.randomUUID();
        EncryptedCode e = cipher.encrypt(code, UUID.randomUUID(), "GIFT-1234-ABCD");
        assertEquals("kek-1", e.keyId());
        assertFalse(contains(e.ciphertext(), "GIFT-1234-ABCD"));
        assertFalse(contains(e.wrappedKey(), "GIFT-1234-ABCD"));
        assertEquals("GIFT-1234-ABCD", cipher.decrypt(code, e));
    }

    @Test
    void eachCodeHasItsOwnDataKey() {
        UUID pool = UUID.randomUUID();
        EncryptedCode a = cipher.encrypt(UUID.randomUUID(), pool, "SAME");
        EncryptedCode b = cipher.encrypt(UUID.randomUUID(), pool, "SAME");
        assertFalse(Arrays.equals(a.wrappedKey(), b.wrappedKey()));
        assertFalse(Arrays.equals(a.ciphertext(), b.ciphertext()));
        assertArrayEquals(a.fingerprint(), b.fingerprint());
        assertFalse(Arrays.equals(a.fingerprint(), cipher.encrypt(UUID.randomUUID(), UUID.randomUUID(), "SAME")
                .fingerprint()));
    }

    @Test
    void aValueCannotBeMovedToAnotherCode() {
        EncryptedCode e = cipher.encrypt(UUID.randomUUID(), UUID.randomUUID(), "GIFT");
        assertThrows(IllegalStateException.class, () -> cipher.decrypt(UUID.randomUUID(), e));
    }

    @Test
    void tamperedCiphertextIsRefused() {
        UUID code = UUID.randomUUID();
        EncryptedCode e = cipher.encrypt(code, UUID.randomUUID(), "GIFT");
        byte[] changed = e.ciphertext().clone();
        changed[changed.length - 1] ^= 1;
        assertThrows(IllegalStateException.class, () -> cipher.decrypt(code,
                new EncryptedCode(changed, e.wrappedKey(), e.keyId(), e.fingerprint())));
    }

    @Test
    void codesStoredWithAnEarlierKeyStayReadableAfterRotation() {
        UUID code = UUID.randomUUID();
        EncryptedCode old = cipher.encrypt(code, UUID.randomUUID(), "OLD-CODE");
        AesGcmCodeCipher rotated = new AesGcmCodeCipher(config(KEY_2, "kek-2", "kek-1=" + KEY_1));
        assertEquals("OLD-CODE", rotated.decrypt(code, old));
        assertEquals("kek-2", rotated.encrypt(UUID.randomUUID(), UUID.randomUUID(), "NEW").keyId());
        AesGcmCodeCipher withoutOld = new AesGcmCodeCipher(config(KEY_2, "kek-2", null));
        assertThrows(IllegalStateException.class, () -> withoutOld.decrypt(code, old));
    }

    @Test
    void startUpFailsWithoutAValidKey() {
        assertThrows(IllegalStateException.class, () -> new AesGcmCodeCipher(config("c2hvcnQ=", "kek-1", null)));
        assertThrows(IllegalStateException.class, () -> new AesGcmCodeCipher(config("not base64!", "kek-1", null)));
        assertThrows(IllegalStateException.class, () -> new AesGcmCodeCipher(config(KEY_1, " ", null)));
    }

    private static boolean contains(byte[] haystack, String needle) {
        return new String(haystack, StandardCharsets.ISO_8859_1).contains(needle);
    }
}
