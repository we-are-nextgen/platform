package org.ngplatform.reward.application.port;

import org.ngplatform.reward.domain.EncryptedCode;

import java.util.UUID;

/**
 * Envelope encryption of reward codes (LLD 13, 23.6; decided on #45): a data key per code, wrapped by a
 * key-encryption key. The code's ID is bound to the ciphertext, so a value cannot be moved to another row. A code is
 * decrypted only in ClaimReward, after step-up.
 */
public interface CodeCipher {

    EncryptedCode encrypt(UUID codeId, UUID poolId, String value);

    String decrypt(UUID codeId, EncryptedCode code);
}
