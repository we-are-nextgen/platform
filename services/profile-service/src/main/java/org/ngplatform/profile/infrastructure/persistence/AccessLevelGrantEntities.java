package org.ngplatform.profile.infrastructure.persistence;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.UUID;

/** Panache access to AccessLevelGrantEntity; used only by its port adapter. */
@ApplicationScoped
public class AccessLevelGrantEntities implements PanacheRepositoryBase<AccessLevelGrantEntity, UUID> {
}
