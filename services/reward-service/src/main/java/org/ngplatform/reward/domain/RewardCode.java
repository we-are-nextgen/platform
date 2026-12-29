package org.ngplatform.reward.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

public record RewardCode(UUID id, UUID poolId, EncryptedCode value, String valueHint, OffsetDateTime expiresAt,
                         CodeState state, UUID assignedRewardId, OffsetDateTime createdAt) {
}
