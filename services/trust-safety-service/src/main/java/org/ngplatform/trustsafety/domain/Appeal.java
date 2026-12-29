package org.ngplatform.trustsafety.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

/** One appeal per sanction, decided through its APPEAL case by a moderator other than the one who applied it. */
public final class Appeal {

    private final UUID id;
    private final UUID sanctionId;
    private final UUID caseId;
    private final UUID appellantId;
    private final String statement;
    private final OffsetDateTime createdAt;
    private AppealStatus status;
    private OffsetDateTime decidedAt;

    public Appeal(UUID id, UUID sanctionId, UUID caseId, UUID appellantId, String statement, AppealStatus status,
                  OffsetDateTime createdAt, OffsetDateTime decidedAt) {
        this.id = id;
        this.sanctionId = sanctionId;
        this.caseId = caseId;
        this.appellantId = appellantId;
        this.statement = statement;
        this.status = status;
        this.createdAt = createdAt;
        this.decidedAt = decidedAt;
    }

    public void decide(boolean upheld, OffsetDateTime now) {
        this.status = upheld ? AppealStatus.UPHELD : AppealStatus.DISMISSED;
        this.decidedAt = now;
    }

    public UUID id() { return id; }
    public UUID sanctionId() { return sanctionId; }
    public UUID caseId() { return caseId; }
    public UUID appellantId() { return appellantId; }
    public String statement() { return statement; }
    public AppealStatus status() { return status; }
    public OffsetDateTime createdAt() { return createdAt; }
    public OffsetDateTime decidedAt() { return decidedAt; }
}
