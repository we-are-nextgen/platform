package org.ngplatform.contribution.application;

import org.ngplatform.contribution.domain.Contribution;
import org.ngplatform.contribution.domain.ContributionVersion;
import org.ngplatform.contribution.domain.Evidence;

import java.util.List;

/** What the use cases return to the API layer. */
public final class Views {

    private Views() {
    }

    /** A contribution with its current version and all its evidence. */
    public record ContributionView(Contribution contribution, ContributionVersion current, List<Evidence> evidence) {
    }
}
