package org.ngplatform.project.application.port;

import org.ngplatform.project.domain.ReviewNote;

public interface ReviewNoteRepository {

    void save(ReviewNote note);
}
