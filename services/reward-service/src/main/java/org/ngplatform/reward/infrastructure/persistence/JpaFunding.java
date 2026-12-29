package org.ngplatform.reward.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.reward.application.port.Funding;
import org.ngplatform.reward.domain.CodePool;
import org.ngplatform.reward.domain.CodeState;
import org.ngplatform.reward.domain.CommitmentStatus;
import org.ngplatform.reward.domain.EncryptedCode;
import org.ngplatform.reward.domain.FundingCommitment;
import org.ngplatform.reward.domain.FundingMethod;
import org.ngplatform.reward.domain.PoolCounts;
import org.ngplatform.reward.domain.RewardCode;
import org.ngplatform.reward.domain.RewardType;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Commitments, pools and codes in schema reward, in native SQL. */
@ApplicationScoped
public class JpaFunding implements Funding {

    private static final String COMMITMENT = """
            select c.id, c.project_id, c.reward_offer_id, c.milestone_id, c.funder_organisation_id, c.type,
                   c.quantity, c.method, c.status, c.accepted_by, c.accepted_at, p.id, c.version, c.created_at
              from reward.funding_commitment c left join reward.code_pool p on p.commitment_id = c.id
            """;
    private static final String POOL = """
            select id, commitment_id, funder_organisation_id, type, description, minimum_usable_days, low_since,
                   created_at
              from reward.code_pool
            """;
    private static final String CODE = """
            select id, pool_id, encrypted_value, wrapped_key, key_id, fingerprint, value_hint, expires_at, state,
                   assigned_reward_id, created_at
              from reward.reward_code
            """;

    private final EntityManager em;

    @Inject
    public JpaFunding(@PersistenceUnit("reward") EntityManager em) {
        this.em = em;
    }

    @Override
    public Optional<FundingCommitment> commitment(UUID id) {
        return first(Sql.query(em, COMMITMENT + " where c.id = ?1").setParameter(1, id).getResultList());
    }

    @Override
    public Optional<FundingCommitment> lockCommitment(UUID id) {
        return first(Sql.query(em, COMMITMENT + " where c.id = ?1 for update of c").setParameter(1, id)
                .getResultList());
    }

    @Override
    public Optional<FundingCommitment> liveCommitmentForOffer(UUID offerId) {
        return first(Sql.query(em, COMMITMENT + " where c.reward_offer_id = ?1 and c.status <> 'WITHDRAWN'")
                .setParameter(1, offerId).getResultList());
    }

    @Override
    public List<FundingCommitment> commitmentsOfProject(UUID projectId, Collection<UUID> funders, UUID after,
                                                        int limit) {
        StringBuilder sql = new StringBuilder(COMMITMENT).append(" where c.project_id = :project");
        if (funders != null) {
            sql.append(" and c.funder_organisation_id in (:funders)");
        }
        if (after != null) {
            sql.append(" and c.id > :after");
        }
        var q = Sql.query(em, sql.append(" order by c.id limit :limit").toString()).setParameter("project", projectId)
                .setParameter("limit", limit);
        if (funders != null) {
            q.setParameterList("funders", funders);
        }
        if (after != null) {
            q.setParameter("after", after);
        }
        return q.getResultList().stream().map(JpaFunding::commitment).toList();
    }

    @Override
    public List<FundingCommitment> lockCoveringCandidates(UUID projectId, UUID milestoneId) {
        return Sql.query(em, COMMITMENT + """
                 where c.project_id = ?1 and c.status = 'COMMITTED'
                   and (c.milestone_id is null or c.milestone_id = ?2)
                 order by (c.milestone_id is null), c.created_at, c.id
                 for update of c
                """).setParameter(1, projectId).setParameter(2, milestoneId, UUID.class).getResultList().stream()
                .map(JpaFunding::commitment).toList();
    }

    @Override
    public int rewardsOn(UUID commitmentId) {
        return Sql.intOf(Sql.query(em,
                        "select count(*) from reward.reward where commitment_id = ?1 and state <> 'WITHDRAWN'")
                .setParameter(1, commitmentId).getSingleResult());
    }

    @Override
    public void insert(FundingCommitment c) {
        Sql.query(em, """
                insert into reward.funding_commitment (id, project_id, reward_offer_id, milestone_id,
                    funder_organisation_id, type, quantity, method, status, accepted_by, accepted_at, version,
                    created_at)
                values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, 0, ?12)
                """).setParameter(1, c.id()).setParameter(2, c.projectId()).setParameter(3, c.rewardOfferId())
                .setParameter(4, c.milestoneId(), UUID.class).setParameter(5, c.funderOrganisationId())
                .setParameter(6, c.type().name()).setParameter(7, c.quantity()).setParameter(8, c.method().name())
                .setParameter(9, c.status().name()).setParameter(10, c.acceptedBy(), UUID.class)
                .setParameter(11, c.acceptedAt(), OffsetDateTime.class).setParameter(12, c.createdAt())
                .executeUpdate();
    }

    @Override
    public void update(FundingCommitment c) {
        Sql.query(em, """
                update reward.funding_commitment set status = ?2, accepted_by = ?3, accepted_at = ?4,
                       version = version + 1
                 where id = ?1
                """).setParameter(1, c.id()).setParameter(2, c.status().name())
                .setParameter(3, c.acceptedBy(), UUID.class).setParameter(4, c.acceptedAt(), OffsetDateTime.class)
                .executeUpdate();
    }

    @Override
    public Optional<CodePool> pool(UUID poolId) {
        List<?> rows = Sql.query(em, POOL + " where id = ?1").setParameter(1, poolId).getResultList();
        return rows.stream().findFirst().map(r -> pool((Object[]) r));
    }

    @Override
    public void insertPool(CodePool p) {
        Sql.query(em, """
                insert into reward.code_pool (id, commitment_id, funder_organisation_id, type, description,
                    minimum_usable_days, created_at)
                values (?1, ?2, ?3, ?4, ?5, ?6, ?7)
                """).setParameter(1, p.id()).setParameter(2, p.commitmentId())
                .setParameter(3, p.funderOrganisationId()).setParameter(4, p.type().name())
                .setParameter(5, p.description(), String.class).setParameter(6, p.minimumUsableDays())
                .setParameter(7, p.createdAt()).executeUpdate();
    }

    @Override
    public void poolLowSince(UUID poolId, OffsetDateTime since) {
        Sql.query(em, "update reward.code_pool set low_since = ?2 where id = ?1").setParameter(1, poolId)
                .setParameter(2, since, OffsetDateTime.class).executeUpdate();
    }

    @Override
    public boolean insertCode(RewardCode c) {
        return Sql.query(em, """
                insert into reward.reward_code (id, pool_id, encrypted_value, wrapped_key, key_id, fingerprint,
                    value_hint, expires_at, state, created_at)
                values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10)
                on conflict (pool_id, fingerprint) do nothing
                """).setParameter(1, c.id()).setParameter(2, c.poolId())
                .setParameter(3, c.value().ciphertext()).setParameter(4, c.value().wrappedKey())
                .setParameter(5, c.value().keyId()).setParameter(6, c.value().fingerprint())
                .setParameter(7, c.valueHint(), String.class).setParameter(8, c.expiresAt())
                .setParameter(9, c.state().name()).setParameter(10, c.createdAt()).executeUpdate() == 1;
    }

    @Override
    public Optional<RewardCode> code(UUID poolId, UUID codeId) {
        return firstCode(Sql.query(em, CODE + " where pool_id = ?1 and id = ?2").setParameter(1, poolId)
                .setParameter(2, codeId).getResultList());
    }

    @Override
    public void revokeCode(UUID codeId) {
        Sql.query(em, "update reward.reward_code set state = 'REVOKED' where id = ?1").setParameter(1, codeId)
                .executeUpdate();
    }

    @Override
    public void revokeAvailableCodes(UUID poolId) {
        Sql.query(em, "update reward.reward_code set state = 'REVOKED' where pool_id = ?1 and state = 'AVAILABLE'")
                .setParameter(1, poolId).executeUpdate();
    }

    @Override
    public Optional<RewardCode> lockNextAvailable(UUID poolId, OffsetDateTime minExpiry) {
        return firstCode(Sql.query(em, CODE + """
                 where pool_id = ?1 and state = 'AVAILABLE' and expires_at > ?2
                 order by expires_at, id
                 limit 1
                 for update skip locked
                """).setParameter(1, poolId).setParameter(2, minExpiry).getResultList());
    }

    @Override
    public void assignCode(UUID codeId, UUID rewardId) {
        Sql.query(em, "update reward.reward_code set state = 'ASSIGNED', assigned_reward_id = ?2 where id = ?1")
                .setParameter(1, codeId).setParameter(2, rewardId).executeUpdate();
    }

    @Override
    public Optional<RewardCode> assignedTo(UUID rewardId) {
        return firstCode(Sql.query(em, CODE + " where assigned_reward_id = ?1 and state = 'ASSIGNED'")
                .setParameter(1, rewardId).getResultList());
    }

    @Override
    public int usableCodes(UUID poolId, OffsetDateTime minExpiry) {
        return Sql.intOf(Sql.query(em, """
                select count(*) from reward.reward_code
                 where pool_id = ?1 and state = 'AVAILABLE' and expires_at > ?2
                """).setParameter(1, poolId).setParameter(2, minExpiry).getSingleResult());
    }

    @Override
    public PoolCounts counts(UUID poolId, OffsetDateTime minExpiry, int quantity) {
        Object[] r = (Object[]) Sql.query(em, """
                select count(*) filter (where state = 'AVAILABLE' and expires_at > ?2),
                       count(*) filter (where state = 'ASSIGNED'),
                       count(*) filter (where state = 'REVOKED'),
                       count(*) filter (where state = 'AVAILABLE' and expires_at <= ?2)
                  from reward.reward_code where pool_id = ?1
                """).setParameter(1, poolId).setParameter(2, minExpiry).getSingleResult();
        int assigned = Sql.intOf(r[1]);
        return new PoolCounts(Sql.intOf(r[0]), assigned, Sql.intOf(r[2]), Sql.intOf(r[3]),
                Math.max(0, quantity - assigned));
    }

    private static Optional<FundingCommitment> first(List<?> rows) {
        return rows.stream().findFirst().map(JpaFunding::commitment);
    }

    private static FundingCommitment commitment(Object row) {
        Object[] r = (Object[]) row;
        return new FundingCommitment(Sql.uuid(r[0]), Sql.uuid(r[1]), Sql.uuid(r[2]), Sql.uuid(r[3]),
                Sql.uuid(r[4]), RewardType.valueOf(Sql.str(r[5])), Sql.intOf(r[6]),
                FundingMethod.valueOf(Sql.str(r[7])), CommitmentStatus.valueOf(Sql.str(r[8])), Sql.uuid(r[9]),
                Sql.time(r[10]), Sql.uuid(r[11]), Sql.longOf(r[12]), Sql.time(r[13]));
    }

    private static CodePool pool(Object[] r) {
        return new CodePool(Sql.uuid(r[0]), Sql.uuid(r[1]), Sql.uuid(r[2]), RewardType.valueOf(Sql.str(r[3])),
                Sql.str(r[4]), Sql.intOf(r[5]), Sql.time(r[6]), Sql.time(r[7]));
    }

    private static Optional<RewardCode> firstCode(List<?> rows) {
        return rows.stream().findFirst().map(row -> {
            Object[] r = (Object[]) row;
            return new RewardCode(Sql.uuid(r[0]), Sql.uuid(r[1]),
                    new EncryptedCode(Sql.bytes(r[2]), Sql.bytes(r[3]), Sql.str(r[4]), Sql.bytes(r[5])),
                    Sql.str(r[6]), Sql.time(r[7]), CodeState.valueOf(Sql.str(r[8])), Sql.uuid(r[9]),
                    Sql.time(r[10]));
        });
    }
}
