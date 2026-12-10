package org.ngplatform.project.application;

import org.ngplatform.project.domain.Milestone;
import org.ngplatform.project.domain.Project;
import org.ngplatform.project.domain.ProjectStatus;
import org.ngplatform.project.domain.RewardOffer;
import org.ngplatform.project.domain.RewardType;

import java.util.List;
import java.util.UUID;

/** What the use cases return to the API layer. */
public final class Views {

    private Views() {
    }

    /** A project with its milestones, reward offers and member count. */
    public record ProjectView(Project project, List<Milestone> milestones, List<RewardOffer> offers, int memberCount) {
    }

    /** Search and list rows; plain values only, because public listings are cached in Redis as JSON. */
    public record ProjectSummaryView(UUID id, UUID organisationId, String organisationName, String title,
                                     String summary, UUID domainId, List<UUID> skillIds, int capacity,
                                     int memberCount, ProjectStatus status, List<RewardType> rewardTypes) {
    }

    /** One page of summaries (concrete type for the Redis cache). */
    public record SummaryPage(List<ProjectSummaryView> items, String nextCursor) {
    }
}
