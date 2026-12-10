package org.ngplatform.project.infrastructure.persistence;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.project.application.port.ReviewNoteRepository;
import org.ngplatform.project.domain.ReviewNote;

@ApplicationScoped
public class JpaReviewNoteRepository implements ReviewNoteRepository {

    private final ReviewNoteEntities store;

    @Inject
    public JpaReviewNoteRepository(ReviewNoteEntities store) {
        this.store = store;
    }

    @Override
    public void save(ReviewNote n) {
        ReviewNoteEntity e = new ReviewNoteEntity();
        e.id = n.id();
        e.projectId = n.projectId();
        e.moderatorSubject = n.moderatorSubject();
        e.reasons = n.reasons();
        e.createdAt = n.createdAt();
        store.persist(e);
    }
}
