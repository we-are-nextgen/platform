package org.ngplatform.project.infrastructure.persistence;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

/** Panache access to ApplicationEntity; used only by its port adapter. */
@ApplicationScoped
public class ApplicationEntities implements PanacheRepositoryBase<ApplicationEntity, UUID> {
}
