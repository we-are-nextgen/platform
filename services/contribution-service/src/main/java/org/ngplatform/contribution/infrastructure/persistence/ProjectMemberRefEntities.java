package org.ngplatform.contribution.infrastructure.persistence;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

/** Panache access to ProjectMemberRefEntity; used only by its port adapter. */
@ApplicationScoped
public class ProjectMemberRefEntities implements PanacheRepositoryBase<ProjectMemberRefEntity, ProjectMemberRefEntity.Key> {
}
