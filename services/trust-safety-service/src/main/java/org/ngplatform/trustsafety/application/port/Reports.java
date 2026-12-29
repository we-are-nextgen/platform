package org.ngplatform.trustsafety.application.port;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Reports filed by signed-in people. */
public interface Reports {

    void save(Report r);

    Report find(UUID id);

    long countSince(UUID reporterId, OffsetDateTime since);

    /** PersonErased: reports stay, without the reporter. */
    void erase(UUID personId);

    record Report(UUID id, UUID caseId, UUID reporterId, String subjectType, UUID subjectId, String category,
                  String detail, OffsetDateTime createdAt) {
    }
}
