package org.ngplatform.contribution.api;

import jakarta.enterprise.context.ApplicationScoped;
import org.ngplatform.contribution.api.generated.model.ContributionCreate;
import org.ngplatform.contribution.api.generated.model.ContributionPage;
import org.ngplatform.contribution.api.generated.model.EvidenceCreate;
import org.ngplatform.contribution.api.generated.model.PublicContribution;
import org.ngplatform.contribution.api.generated.model.PublicContributionPage;
import org.ngplatform.contribution.api.generated.model.VersionCreate;
import org.ngplatform.contribution.application.Views.ContributionView;
import org.ngplatform.contribution.application.port.Page;
import org.ngplatform.contribution.domain.ContributionStatus;
import org.ngplatform.contribution.domain.ContributionType;
import org.ngplatform.contribution.domain.ContributionVersion;
import org.ngplatform.contribution.domain.Evidence;
import org.ngplatform.contribution.domain.EvidenceDraft;
import org.ngplatform.contribution.domain.EvidenceKind;
import org.ngplatform.contribution.domain.VersionDraft;
import org.ngplatform.contribution.domain.Visibility;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/** Maps between the generated API models and the use cases' types (hand-written, as in profile-service). */
@ApplicationScoped
public class ApiMapper {

    // ---------- requests

    public VersionDraft draft(ContributionCreate c) {
        return new VersionDraft(c.getTitle(), c.getScope(), c.getOutcome(), c.getStartedOn(), c.getEndedOn(),
                c.getSkillIds());
    }

    public VersionDraft draft(VersionCreate v) {
        return new VersionDraft(v.getTitle(), v.getScope(), v.getOutcome(), v.getStartedOn(), v.getEndedOn(),
                v.getSkillIds());
    }

    public List<EvidenceDraft> evidence(List<EvidenceCreate> items) {
        return items == null ? List.of() : items.stream().map(this::evidence).toList();
    }

    public EvidenceDraft evidence(EvidenceCreate e) {
        return new EvidenceDraft(e.getKind() == null ? null : EvidenceKind.valueOf(e.getKind().name()),
                e.getExternalRef(), e.getUrl() == null ? null : e.getUrl().toString(), e.getRepositoryId());
    }

    public ContributionType type(org.ngplatform.contribution.api.generated.model.ContributionType t) {
        return ContributionType.valueOf(t.name());
    }

    public Visibility visibility(org.ngplatform.contribution.api.generated.model.Visibility v) {
        return v == null ? null : Visibility.valueOf(v.name());
    }

    public ContributionStatus status(org.ngplatform.contribution.api.generated.model.ContributionStatus s) {
        return s == null ? null : ContributionStatus.valueOf(s.name());
    }

    // ---------- responses

    public org.ngplatform.contribution.api.generated.model.Contribution contribution(ContributionView v) {
        var c = v.contribution();
        var out = new org.ngplatform.contribution.api.generated.model.Contribution();
        out.setId(c.id());
        out.setContributorId(c.contributorId());
        out.setProjectId(c.projectId());
        out.setMilestoneId(c.milestoneId());
        out.setType(org.ngplatform.contribution.api.generated.model.ContributionType.fromString(c.type().name()));
        out.setLevel(c.level());
        out.setStatus(org.ngplatform.contribution.api.generated.model.ContributionStatus.fromString(c.status().name()));
        out.setVisibility(org.ngplatform.contribution.api.generated.model.Visibility.fromString(c.visibility().name()));
        out.setCurrentVersion(version(v.current()));
        out.setVersionCount(c.currentVersion());
        out.setEvidence(v.evidence().stream().map(this::evidence).toList());
        out.setOpenFlags(new ArrayList<>());
        out.setSubmittedAt(c.submittedAt());
        out.setVerifiedAt(c.verifiedAt());
        out.setVersion(c.version());
        return out;
    }

    public org.ngplatform.contribution.api.generated.model.ContributionVersion version(ContributionVersion v) {
        var out = new org.ngplatform.contribution.api.generated.model.ContributionVersion();
        out.setNumber(v.number());
        out.setTitle(v.title());
        out.setScope(v.scope());
        out.setOutcome(v.outcome());
        out.setStartedOn(v.startedOn());
        out.setEndedOn(v.endedOn());
        out.setSkillIds(new ArrayList<>(v.skillIds()));
        out.setCreatedBy(v.createdBy());
        out.setCreatedAt(v.createdAt());
        return out;
    }

    public org.ngplatform.contribution.api.generated.model.Evidence evidence(Evidence e) {
        var out = new org.ngplatform.contribution.api.generated.model.Evidence();
        out.setId(e.id());
        out.setVersionNumber(e.versionNumber());
        out.setKind(org.ngplatform.contribution.api.generated.model.EvidenceKind.fromString(e.kind().name()));
        out.setExternalRef(e.externalRef());
        out.setUrl(e.url() == null ? null : URI.create(e.url()));
        out.setRepositoryId(e.repositoryId());
        out.setMatchedAccount(e.matchedAccount());
        out.setMachineVerified(e.machineVerified());
        out.setFetchedAt(e.fetchedAt());
        return out;
    }

    public ContributionPage page(Page<ContributionView> page) {
        var out = new ContributionPage();
        out.setItems(page.items().stream().map(this::contribution).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }

    public PublicContributionPage publicPage(Page<ContributionView> page) {
        var out = new PublicContributionPage();
        out.setItems(page.items().stream().map(this::publicContribution).toList());
        out.setNextCursor(page.nextCursor());
        return out;
    }

    private PublicContribution publicContribution(ContributionView v) {
        var c = v.contribution();
        var out = new PublicContribution();
        out.setId(c.id());
        out.setContributorId(c.contributorId());
        out.setProjectId(c.projectId());
        out.setType(org.ngplatform.contribution.api.generated.model.ContributionType.fromString(c.type().name()));
        out.setLevel(c.level());
        out.setTitle(v.current().title());
        out.setSkillIds(new ArrayList<>(v.current().skillIds()));
        out.setOutcome(v.current().outcome());
        out.setVerifiedAt(c.verifiedAt());
        return out;
    }
}
