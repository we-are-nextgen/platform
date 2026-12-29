package org.ngplatform.trustsafety.application.port;

import org.ngplatform.trustsafety.domain.Appeal;
import org.ngplatform.trustsafety.domain.Sanction;
import org.ngplatform.trustsafety.domain.SanctionSubject;
import org.ngplatform.trustsafety.domain.SanctionType;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Sanctions and their appeals. */
public interface Sanctions {

    void save(Sanction s);

    void update(Sanction s);

    Optional<Sanction> find(UUID id);

    Optional<Sanction> lock(UUID id);

    List<UUID> idsOfCase(UUID caseId);

    /** Whether another active sanction of this type is on the subject, so lifting one does not end the effect. */
    boolean otherActive(SanctionSubject subjectType, UUID subjectId, SanctionType type, UUID excluding);

    /** Sanctions on the person or on organisations in the list, newest first. */
    List<Sanction> ofSubjects(UUID personId, Collection<UUID> organisationIds, UUID after, int limit);

    /** Active sanctions whose until date has passed. */
    List<UUID> due(OffsetDateTime now, int limit);

    void saveAppeal(Appeal a);

    void updateAppeal(Appeal a);

    Optional<Appeal> appealOf(UUID sanctionId);

    Optional<Appeal> appealOfCase(UUID caseId);

    /** PersonErased: the person's ID leaves appeals and the applied-by of sanctions. */
    void erase(UUID personId);
}
