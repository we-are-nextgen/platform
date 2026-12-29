package org.ngplatform.reward.infrastructure.persistence;

import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.ngplatform.platform.ids.Ids;
import org.ngplatform.reward.application.port.Rewards;
import org.ngplatform.reward.domain.FundingMethod;
import org.ngplatform.reward.domain.HoldReason;
import org.ngplatform.reward.domain.Reward;
import org.ngplatform.reward.domain.RewardState;
import org.ngplatform.reward.domain.RewardType;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Rewards, their history and identity status in schema reward, in native SQL. */
@ApplicationScoped
public class JpaRewards implements Rewards {

    private static final String REWARD = """
            select id, contributor_id, contribution_id, allocation_id, project_id, commitment_id, type, method, state,
                   array_to_string(hold_reasons, ','), due_on, delivered_at, revealed_at, fulfilled_at,
                   problem_case_id, version, created_at
              from reward.reward
            """;

    private final EntityManager em;

    @Inject
    public JpaRewards(@PersistenceUnit("reward") EntityManager em) {
        this.em = em;
    }

    @Override
    public Optional<Reward> find(UUID id) {
        return first(Sql.query(em, REWARD + " where id = ?1").setParameter(1, id).getResultList());
    }

    @Override
    public Optional<Reward> lock(UUID id) {
        return first(Sql.query(em, REWARD + " where id = ?1 for update").setParameter(1, id).getResultList());
    }

    @Override
    public Optional<Reward> lockByContribution(UUID contributionId) {
        return first(Sql.query(em, REWARD + " where contribution_id = ?1 for update").setParameter(1, contributionId)
                .getResultList());
    }

    @Override
    public List<Reward> lockOpenOf(UUID personId) {
        return all(Sql.query(em, REWARD + """
                 where contributor_id = ?1 and state in ('EARNED', 'HELD') order by id for update
                """).setParameter(1, personId).getResultList());
    }

    @Override
    public List<Reward> ofContributor(UUID personId, RewardState state, UUID after, int limit) {
        StringBuilder sql = new StringBuilder(REWARD)
                .append(" where contributor_id = :person and contribution_id is not null");
        if (state != null) {
            sql.append(" and state = :state");
        }
        if (after != null) {
            sql.append(" and id < :after");
        }
        var q = Sql.query(em, sql.append(" order by id desc limit :limit").toString()).setParameter("person", personId)
                .setParameter("limit", limit);
        if (state != null) {
            q.setParameter("state", state.name());
        }
        if (after != null) {
            q.setParameter("after", after);
        }
        return all(q.getResultList());
    }

    @Override
    public List<UUID> waitingForCode(UUID commitmentId, int limit) {
        return ids(Sql.query(em, """
                select id from reward.reward
                 where commitment_id = ?1 and state = 'EARNED' and method = 'CODE_POOL'
                 order by created_at, id limit ?2
                """).setParameter(1, commitmentId).setParameter(2, limit).getResultList());
    }

    @Override
    public List<UUID> fulfilmentDue(OffsetDateTime before, int limit) {
        return ids(Sql.query(em, """
                select id from reward.reward
                 where state = 'DELIVERED'
                   and ((method = 'FUNDER_DELIVERS' and delivered_at < ?1)
                     or (method = 'CODE_POOL' and revealed_at < ?1))
                 order by id limit ?2
                """).setParameter(1, before).setParameter(2, limit).getResultList());
    }

    @Override
    public List<UUID> unclaimedExpired(OffsetDateTime before, int limit) {
        return ids(Sql.query(em, """
                select r.id from reward.reward r
                 where r.state = 'DELIVERED' and r.method = 'CODE_POOL' and r.revealed_at is null
                   and exists (select 1 from reward.reward_code c
                                where c.assigned_reward_id = r.id and c.state = 'ASSIGNED' and c.expires_at < ?1)
                 order by r.id limit ?2
                """).setParameter(1, before).setParameter(2, limit).getResultList());
    }

    @Override
    public List<UUID> ofAllocation(UUID allocationId) {
        return ids(Sql.query(em, "select id from reward.reward where allocation_id = ?1 order by id")
                .setParameter(1, allocationId).getResultList());
    }

    @Override
    public void insert(Reward r) {
        Sql.query(em, """
                insert into reward.reward (id, contributor_id, contribution_id, allocation_id, project_id,
                    commitment_id, type, method, state, hold_reasons, version, created_at)
                values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, string_to_array(?10, ','), 0, ?11)
                """).setParameter(1, r.id()).setParameter(2, r.contributorId())
                .setParameter(3, r.contributionId(), UUID.class).setParameter(4, r.allocationId(), UUID.class)
                .setParameter(5, r.projectId()).setParameter(6, r.commitmentId()).setParameter(7, r.type().name())
                .setParameter(8, r.method().name()).setParameter(9, r.state().name())
                .setParameter(10, holds(r.holds())).setParameter(11, r.createdAt()).executeUpdate();
    }

    @Override
    public void update(Reward r) {
        Sql.query(em, """
                update reward.reward
                   set state = ?2, hold_reasons = string_to_array(?3, ','), due_on = ?4, delivered_at = ?5,
                       revealed_at = ?6, fulfilled_at = ?7, problem_case_id = ?8, version = version + 1
                 where id = ?1
                """).setParameter(1, r.id()).setParameter(2, r.state().name()).setParameter(3, holds(r.holds()))
                .setParameter(4, r.dueOn(), LocalDate.class)
                .setParameter(5, r.deliveredAt(), OffsetDateTime.class)
                .setParameter(6, r.revealedAt(), OffsetDateTime.class)
                .setParameter(7, r.fulfilledAt(), OffsetDateTime.class)
                .setParameter(8, r.problemCaseId(), UUID.class).executeUpdate();
    }

    @Override
    public void history(UUID rewardId, String from, String to, UUID actorId, String reason, OffsetDateTime at) {
        Sql.query(em, """
                insert into reward.reward_event (id, reward_id, from_state, to_state, actor_id, reason, at)
                values (?1, ?2, ?3, ?4, ?5, ?6, ?7)
                """).setParameter(1, Ids.newId()).setParameter(2, rewardId).setParameter(3, from, String.class)
                .setParameter(4, to).setParameter(5, actorId, UUID.class).setParameter(6, reason, String.class)
                .setParameter(7, at).executeUpdate();
    }

    @Override
    public boolean identityPassed(UUID personId) {
        return Sql.query(em, "select passed from reward.identity_status where person_id = ?1")
                .setParameter(1, personId).getResultList().stream().findFirst().map(Boolean.TRUE::equals)
                .orElse(false);
    }

    @Override
    public void identity(UUID personId, boolean passed, OffsetDateTime at) {
        Sql.query(em, """
                insert into reward.identity_status (person_id, passed, updated_at) values (?1, ?2, ?3)
                on conflict (person_id) do update set passed = excluded.passed, updated_at = excluded.updated_at
                """).setParameter(1, personId).setParameter(2, passed).setParameter(3, at).executeUpdate();
    }

    @Override
    public void erase(UUID personId, UUID pseudonym) {
        Sql.query(em, "update reward.reward set contributor_id = ?2 where contributor_id = ?1")
                .setParameter(1, personId).setParameter(2, pseudonym).executeUpdate();
        Sql.query(em, "update reward.reward_event set actor_id = ?2 where actor_id = ?1")
                .setParameter(1, personId).setParameter(2, pseudonym).executeUpdate();
        Sql.query(em, "delete from reward.identity_status where person_id = ?1").setParameter(1, personId)
                .executeUpdate();
    }

    private static String holds(Set<HoldReason> holds) {
        return holds.stream().map(Enum::name).sorted().collect(Collectors.joining(","));
    }

    private static Optional<Reward> first(List<?> rows) {
        return rows.stream().findFirst().map(JpaRewards::reward);
    }

    private static List<Reward> all(List<?> rows) {
        return rows.stream().map(JpaRewards::reward).toList();
    }

    private static List<UUID> ids(List<?> rows) {
        return rows.stream().map(Sql::uuid).toList();
    }

    private static Reward reward(Object row) {
        Object[] r = (Object[]) row;
        String holdText = Sql.str(r[9]);
        Set<HoldReason> holds = holdText == null || holdText.isBlank() ? EnumSet.noneOf(HoldReason.class)
                : Arrays.stream(holdText.split(",")).map(HoldReason::valueOf)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(HoldReason.class)));
        return new Reward(Sql.uuid(r[0]), Sql.uuid(r[1]), Sql.uuid(r[2]), Sql.uuid(r[3]), Sql.uuid(r[4]),
                Sql.uuid(r[5]), RewardType.valueOf(Sql.str(r[6])), FundingMethod.valueOf(Sql.str(r[7])),
                RewardState.valueOf(Sql.str(r[8])), holds, Sql.date(r[10]), Sql.time(r[11]), Sql.time(r[12]),
                Sql.time(r[13]), Sql.uuid(r[14]), Sql.longOf(r[15]), Sql.time(r[16]));
    }
}
