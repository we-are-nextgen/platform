package org.ngplatform.profile.domain;

import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.FieldError;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** A person blocks another person or an organisation; hides them from contact requests (LLD 23.1). */
public record Block(UUID id, UUID blockerId, UUID blockedPersonId, UUID blockedOrganisationId,
                    OffsetDateTime createdAt) {

    public Block {
        Objects.requireNonNull(id);
        Objects.requireNonNull(blockerId);
        if ((blockedPersonId == null) == (blockedOrganisationId == null)) {
            throw Errors.validation(List.of(new FieldError("personId", "ONE_OF",
                    "Give exactly one of personId and organisationId")));
        }
        if (blockerId.equals(blockedPersonId)) {
            throw Errors.validation(List.of(new FieldError("personId", "SELF", "You cannot block yourself")));
        }
    }
}
