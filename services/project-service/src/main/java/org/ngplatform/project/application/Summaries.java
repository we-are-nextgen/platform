package org.ngplatform.project.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.project.application.Views.ProjectSummaryView;
import org.ngplatform.project.application.port.MemberRepository;
import org.ngplatform.project.application.port.OrganisationDirectory;
import org.ngplatform.project.application.port.RewardOfferRepository;
import org.ngplatform.project.domain.OfferStatus;
import org.ngplatform.project.domain.Project;
import org.ngplatform.project.domain.RewardOffer;
import org.ngplatform.project.domain.RewardType;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Builds list rows: organisation name, active member count and the reward types on offer. */
@ApplicationScoped
public class Summaries {

    private final MemberRepository members;
    private final RewardOfferRepository offers;
    private final OrganisationDirectory organisations;

    @Inject
    public Summaries(MemberRepository members, RewardOfferRepository offers, OrganisationDirectory organisations) {
        this.members = members;
        this.offers = offers;
        this.organisations = organisations;
    }

    public List<ProjectSummaryView> of(List<Project> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = list.stream().map(Project::id).toList();
        Map<UUID, Integer> counts = members.countActive(ids);
        Map<UUID, String> names = organisations.names(list.stream().map(Project::organisationId).distinct().toList());
        Map<UUID, List<RewardType>> types = offers.listByProjects(ids).stream()
                .filter(o -> o.status() != OfferStatus.WITHDRAWN)
                .collect(Collectors.groupingBy(RewardOffer::projectId,
                        Collectors.mapping(RewardOffer::type, Collectors.collectingAndThen(Collectors.toList(),
                                l -> l.stream().distinct().sorted().toList()))));
        return list.stream().map(p -> new ProjectSummaryView(p.id(), p.organisationId(),
                names.get(p.organisationId()), p.title(), p.summary(), p.domainId(), p.skillIds(), p.capacity(),
                counts.getOrDefault(p.id(), 0), p.status(), types.getOrDefault(p.id(), List.of()))).toList();
    }
}
