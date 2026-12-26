package org.ngplatform.contribution.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.panache.common.Parameters;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.ngplatform.contribution.application.port.ContributionRepository;
import org.ngplatform.contribution.domain.Contribution;
import org.ngplatform.contribution.domain.ContributionStatus;
import org.ngplatform.contribution.domain.ContributionVersion;
import org.ngplatform.contribution.domain.Evidence;
import org.ngplatform.contribution.domain.IntegrityFlag;
import org.ngplatform.contribution.domain.Visibility;
import org.ngplatform.platform.errors.PlatformException;
import org.ngplatform.platform.errors.SharedErrorCodes;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@ApplicationScoped
public class JpaContributionRepository implements ContributionRepository {

    static final UUID MIN = new UUID(0, 0);

    private final ContributionEntities store;
    private final ContributionVersionEntities versions;
    private final EvidenceEntities evidence;
    private final ObjectMapper json;
    private final Clock clock;

    @Inject
    public JpaContributionRepository(ContributionEntities store, ContributionVersionEntities versions,
                                     EvidenceEntities evidence, ObjectMapper json, Clock clock) {
        this.store = store;
        this.versions = versions;
        this.evidence = evidence;
        this.json = json;
        this.clock = clock;
    }

    @Override
    public Optional<Contribution> findById(UUID id) {
        return store.findByIdOptional(id).map(JpaContributionRepository::toDomain);
    }

    @Override
    public void save(Contribution c) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        ContributionEntity e = store.findByIdOptional(c.id()).orElse(null);
        if (e == null) {
            e = new ContributionEntity();
            e.id = c.id();
            e.contributorId = c.contributorId();
            e.projectId = c.projectId();
            e.milestoneId = c.milestoneId();
            e.type = c.type();
            e.submittedAt = c.submittedAt();
            e.createdAt = now;
            copy(c, e, now);
            store.persist(e);
        } else {
            if (e.version != c.version()) {
                throw new PlatformException(SharedErrorCodes.PRECONDITION_FAILED, 412,
                        "The contribution changed meanwhile");
            }
            copy(c, e, now);
        }
        store.flush();
        c.versionIs(e.version);
    }

    @Override
    public void addVersion(ContributionVersion v) {
        ContributionVersionEntity e = new ContributionVersionEntity();
        e.key = new ContributionVersionEntity.Key(v.contributionId(), v.number());
        e.title = v.title();
        e.scope = v.scope();
        e.outcome = v.outcome();
        e.startedOn = v.startedOn();
        e.endedOn = v.endedOn();
        e.skillIds.addAll(v.skillIds());
        e.createdBy = v.createdBy();
        e.createdAt = v.createdAt();
        versions.persist(e);
    }

    @Override
    public void addEvidence(Evidence item) {
        EvidenceEntity e = new EvidenceEntity();
        e.id = item.id();
        e.contributionId = item.contributionId();
        e.versionNumber = item.versionNumber();
        e.kind = item.kind();
        e.externalRef = item.externalRef();
        e.url = item.url();
        e.repositoryId = item.repositoryId();
        e.matchedAccount = item.matchedAccount();
        e.machineVerified = item.machineVerified();
        e.fetchedAt = item.fetchedAt();
        e.createdAt = OffsetDateTime.now(clock);
        evidence.persist(e);
    }

    @Override
    public Optional<ContributionVersion> findVersion(UUID contributionId, int number) {
        return versions.findByIdOptional(new ContributionVersionEntity.Key(contributionId, number))
                .map(JpaContributionRepository::toDomain);
    }

    @Override
    public Map<UUID, ContributionVersion> currentVersions(Collection<Contribution> contributions) {
        Map<UUID, ContributionVersion> out = new HashMap<>();
        if (contributions.isEmpty()) {
            return out;
        }
        List<ContributionVersionEntity.Key> keys = contributions.stream()
                .map(c -> new ContributionVersionEntity.Key(c.id(), c.currentVersion())).toList();
        versions.list("key in ?1", keys).forEach(e -> out.put(e.key.contributionId(), toDomain(e)));
        return out;
    }

    @Override
    public List<Evidence> evidence(UUID contributionId) {
        return evidence.list("contributionId = ?1 order by id", contributionId).stream()
                .map(JpaContributionRepository::toDomain).toList();
    }

    @Override
    public Map<UUID, List<Evidence>> evidence(Collection<UUID> contributionIds) {
        if (contributionIds.isEmpty()) {
            return Map.of();
        }
        return evidence.list("contributionId in ?1 order by id", contributionIds).stream()
                .map(JpaContributionRepository::toDomain)
                .collect(Collectors.groupingBy(Evidence::contributionId));
    }

    @Override
    public Optional<Evidence> findEvidence(UUID evidenceId) {
        return evidence.findByIdOptional(evidenceId).map(JpaContributionRepository::toDomain);
    }

    @Override
    public List<Evidence> evidenceFor(UUID repositoryId, String externalRef) {
        return evidence.list("repositoryId = ?1 and externalRef = ?2 order by id", repositoryId, externalRef).stream()
                .map(JpaContributionRepository::toDomain).toList();
    }

    @Override
    public void updateEvidence(Evidence item) {
        EvidenceEntity e = evidence.findById(item.id());
        e.matchedAccount = item.matchedAccount();
        e.machineVerified = item.machineVerified();
        e.fetchedAt = item.fetchedAt();
        evidence.flush();
    }

    @Override
    public void addFlag(IntegrityFlag flag) {
        try {
            store.getEntityManager().createNativeQuery("""
                            insert into contribution.integrity_flag (id, contribution_id, kind, detail, status, created_at)
                            values (?1, ?2, ?3, cast(?4 as jsonb), ?5, ?6)""")
                    .setParameter(1, flag.id()).setParameter(2, flag.contributionId())
                    .setParameter(3, flag.kind().name()).setParameter(4, json.writeValueAsString(flag.detail()))
                    .setParameter(5, flag.status().name()).setParameter(6, flag.createdAt())
                    .executeUpdate();
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Flag detail is not JSON", e);
        }
    }

    @Override
    public void anonymise(UUID personId, UUID pseudonym) {
        var em = store.getEntityManager();
        em.flush();
        em.createNativeQuery("""
                        update contribution.contribution_version set title = 'Erased', scope = 'Erased',
                          outcome = null, created_by = ?2
                        where contribution_id in (select id from contribution.contribution where contributor_id = ?1)""")
                .setParameter(1, personId).setParameter(2, pseudonym).executeUpdate();
        em.createNativeQuery("""
                        update contribution.evidence set external_ref = null, url = null, matched_account = null
                        where contribution_id in (select id from contribution.contribution where contributor_id = ?1)""")
                .setParameter(1, personId).executeUpdate();
        em.createNativeQuery("""
                        update contribution.contribution set contributor_id = ?2, visibility = 'PRIVATE',
                          updated_at = now(), version = version + 1
                        where contributor_id = ?1""")
                .setParameter(1, personId).setParameter(2, pseudonym).executeUpdate();
        em.clear();
    }

    @Override
    public List<OffsetDateTime> submittedSince(UUID contributorId, OffsetDateTime since) {
        return store.getEntityManager().createQuery("""
                        select c.submittedAt from ContributionEntity c
                        where c.contributorId = :person and c.submittedAt > :since order by c.submittedAt""",
                        OffsetDateTime.class)
                .setParameter("person", contributorId).setParameter("since", since).getResultList();
    }

    @Override
    public List<Contribution> listByContributor(UUID contributorId, ContributionStatus status, UUID projectId,
                                                UUID after, int max) {
        StringBuilder q = new StringBuilder("contributorId = :person and id > :after");
        Parameters p = Parameters.with("person", contributorId).and("after", after == null ? MIN : after);
        if (status != null) {
            q.append(" and status = :status");
            p.and("status", status);
        }
        if (projectId != null) {
            q.append(" and projectId = :project");
            p.and("project", projectId);
        }
        return page(q, p, max);
    }

    @Override
    public List<Contribution> listByProject(UUID projectId, ContributionStatus status, UUID viewer, UUID after,
                                            int max) {
        StringBuilder q = new StringBuilder("projectId = :project and id > :after");
        Parameters p = Parameters.with("project", projectId).and("after", after == null ? MIN : after);
        if (status != null) {
            q.append(" and status = :status");
            p.and("status", status);
        }
        if (viewer != null) {
            q.append(" and (visibility <> :private or contributorId = :viewer)");
            p.and("private", Visibility.PRIVATE).and("viewer", viewer);
        }
        return page(q, p, max);
    }

    @Override
    public List<Contribution> listVisible(UUID contributorId, ContributionStatus status, Set<Visibility> visibilities,
                                          UUID after, int max) {
        StringBuilder q = new StringBuilder(
                "contributorId = :person and status = :status and visibility in :visibilities and id > :after");
        Parameters p = Parameters.with("person", contributorId).and("status", status)
                .and("visibilities", visibilities).and("after", after == null ? MIN : after);
        return page(q, p, max);
    }

    private List<Contribution> page(StringBuilder q, Parameters p, int max) {
        return store.find(q.append(" order by id").toString(), p).page(0, max).list().stream()
                .map(JpaContributionRepository::toDomain).toList();
    }

    private static void copy(Contribution c, ContributionEntity e, OffsetDateTime now) {
        e.currentVersion = c.currentVersion();
        e.level = (short) c.level();
        e.status = c.status();
        e.visibility = c.visibility();
        e.verifiedAt = c.verifiedAt();
        e.rewardDelivered = c.isRewardDelivered();
        e.updatedAt = now;
    }

    static Contribution toDomain(ContributionEntity e) {
        return new Contribution(e.id, e.contributorId, e.projectId, e.milestoneId, e.type, e.currentVersion, e.level,
                e.status, e.visibility, e.submittedAt, e.verifiedAt, e.rewardDelivered, e.version);
    }

    static ContributionVersion toDomain(ContributionVersionEntity e) {
        return new ContributionVersion(e.key.contributionId(), e.key.number(), e.title, e.scope, e.outcome,
                e.startedOn, e.endedOn, new ArrayList<>(e.skillIds), e.createdBy, e.createdAt);
    }

    static Evidence toDomain(EvidenceEntity e) {
        return new Evidence(e.id, e.contributionId, e.versionNumber, e.kind, e.externalRef, e.url, e.repositoryId,
                e.matchedAccount, e.machineVerified, e.fetchedAt);
    }
}
