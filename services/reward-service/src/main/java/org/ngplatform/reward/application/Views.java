package org.ngplatform.reward.application;

import org.ngplatform.reward.domain.CodePool;
import org.ngplatform.reward.domain.PoolCounts;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Read results of the use cases. */
public final class Views {

    private Views() {
    }

    public record PoolView(CodePool pool, PoolCounts counts) {
    }

    public record Rejection(int index, String code) {
    }

    public record UploadResult(int accepted, List<Rejection> rejected) {
    }

    /** A code shown to its contributor after step-up; never cached or logged. */
    public record RevealedCode(UUID rewardId, String code, String valueHint, OffsetDateTime expiresAt,
                               String instructions) {
    }

    public record CodeInput(String value, OffsetDateTime expiresAt, String valueHint) {
    }

    public record AllocationView(UUID allocationId, UUID poolId, UUID personId, List<UUID> rewardIds) {
    }
}
