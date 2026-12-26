package org.ngplatform.contribution.infrastructure.persistence;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

/** Panache access to ContributionVersionEntity; used only by its port adapter. */
@ApplicationScoped
public class ContributionVersionEntities implements PanacheRepositoryBase<ContributionVersionEntity, ContributionVersionEntity.Key> {
}
