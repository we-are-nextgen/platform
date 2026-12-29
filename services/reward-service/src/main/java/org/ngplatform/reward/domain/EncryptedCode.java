package org.ngplatform.reward.domain;

/**
 * A code as stored: the value encrypted with its own data key, that key wrapped by the key-encryption key keyId, and
 * a keyed fingerprint to find duplicates. Never holds the readable value.
 */
public record EncryptedCode(byte[] ciphertext, byte[] wrappedKey, String keyId, byte[] fingerprint) {
}
