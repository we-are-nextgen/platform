package org.ngplatform.contribution.infrastructure.persistence;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

/** Panache access to ProjectRefEntity; used only by its port adapter. */
@ApplicationScoped
public class ProjectRefEntities implements PanacheRepositoryBase<ProjectRefEntity, UUID> {
}
