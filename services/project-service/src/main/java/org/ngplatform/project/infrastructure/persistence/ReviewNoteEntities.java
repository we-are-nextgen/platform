package org.ngplatform.project.infrastructure.persistence;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

/** Panache access to ReviewNoteEntity; used only by its port adapter. */
@ApplicationScoped
public class ReviewNoteEntities implements PanacheRepositoryBase<ReviewNoteEntity, UUID> {
}
