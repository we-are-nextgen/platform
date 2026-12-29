package org.ngplatform.repo.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;
import org.ngplatform.repo.application.port.Erasure;
import org.ngplatform.repo.application.port.ReadModels;
import org.ngplatform.repo.application.port.SignalsCache;
import org.ngplatform.repo.domain.ProjectRole;
import org.ngplatform.repo.domain.ProjectState;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Keeps the copies of project and organisation data this service needs (LLD 23.5): project roles protect linking
 * and listing repositories, project states drive unlinking of closed projects, organisation states block claims.
 */
@ApplicationScoped
public class EventHandlers {

    private static final Logger LOG = Logger.getLogger(EventHandlers.class);

    private final ReadModels readModels;
    private final Erasure erasure;
    private final SignalsCache signalsCache;

    @Inject
    public EventHandlers(ReadModels readModels, Erasure erasure, SignalsCache signalsCache) {
        this.readModels = readModels;
        this.erasure = erasure;
        this.signalsCache = signalsCache;
    }

    /**
     * PersonErased: the person's memberships, and everything held about the GitHub accounts they had linked
     * (signals, evidence authors, installers). The cached signals go once the erasure commits.
     */
    @Transactional
    public void personErased(UUID personId, List<Long> linkedAccountIds) {
        int changed = erasure.erase(personId, linkedAccountIds);
        signalsCache.evictAfterCommit(linkedAccountIds);
        LOG.infof("Erased person %s: %d rows changed", personId, changed);
    }

    @Transactional
    public void projectStateChanged(UUID projectId, UUID organisationId, ProjectState state, OffsetDateTime at) {
        readModels.projectState(projectId, organisationId, state, at);
    }

    @Transactional
    public void memberAdded(UUID projectId, UUID organisationId, UUID personId, ProjectRole role) {
        readModels.memberAdded(projectId, organisationId, personId, role);
    }

    @Transactional
    public void memberRemoved(UUID projectId, UUID personId) {
        readModels.memberRemoved(projectId, personId);
    }

    @Transactional
    public void organisationChanged(UUID organisationId, String status) {
        readModels.organisationStatus(organisationId, status);
    }
}
