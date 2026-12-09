package org.ngplatform.profile.infrastructure.persistence;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;


/** Panache access to IdempotencyKeyEntity; used only by its port adapter. */
@ApplicationScoped
public class IdempotencyKeyEntities implements PanacheRepositoryBase<IdempotencyKeyEntity, String> {
}
