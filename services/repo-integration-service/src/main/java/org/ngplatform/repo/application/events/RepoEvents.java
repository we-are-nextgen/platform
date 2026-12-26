package org.ngplatform.repo.application.events;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.ngplatform.repo.domain.Installation;
import org.ngplatform.repo.domain.InstallationStatus;

import java.util.UUID;

/** Event data of contracts/asyncapi.yaml; published through the outbox (LLD 6). Absent values are left out. */
public final class RepoEvents {

    public static final String INSTALLATION_CHANGED = "InstallationChanged";

    private RepoEvents() {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record InstallationChanged(UUID installationId, long externalInstallationId, String accountLogin,
                                      UUID organisationId, InstallationStatus status) {
        public static InstallationChanged of(Installation i) {
            return new InstallationChanged(i.id(), i.externalInstallationId(), i.accountLogin(), i.organisationId(),
                    i.status());
        }
    }
}
