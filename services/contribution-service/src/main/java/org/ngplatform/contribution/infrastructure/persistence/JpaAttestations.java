package org.ngplatform.contribution.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.hibernate.orm.PersistenceUnit;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.ngplatform.contribution.application.port.AttestationRepository;
import org.ngplatform.contribution.application.port.DisputeRepository;
import org.ngplatform.contribution.application.port.IntegrityFlagRepository;
import org.ngplatform.contribution.domain.Attestation;
import org.ngplatform.contribution.domain.AttestationDecision;
import org.ngplatform.contribution.domain.Dispute;
import org.ngplatform.contribution.domain.DisputeStatus;
import org.ngplatform.contribution.domain.IntegrityFlag;
import org.ngplatform.contribution.domain.IntegrityFlagKind;
import org.ngplatform.contribution.domain.IntegrityFlagStatus;
import org.ngplatform.contribution.domain.VerifierBasis;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Attestations, disputes and integrity flags (V3__attestation.sql) in plain SQL: each is written once and changes
 * in one or two columns afterwards, so they need no entity life cycle.
 */
@ApplicationScoped
public class JpaAttestations implements AttestationRepository, DisputeRepository, IntegrityFlagRepository {

    private static final String ATTESTATION = """
            select a.id, a.contribution_id, a.version_number, a.verifier_id, a.decision, a.level_granted, a.comment,
              a.verifier_basis, cast(a.eligibility_snapshot as text), a.counts_for_skills, a.created_at,
              (select string_agg(cast(s.skill_id as text), ',' order by s.position)
                 from contribution.attestation_skill s where s.attestation_id = a.id)
            from contribution.attestation a""";
    private static final String DISPUTE = """
            select id, contribution_id, raised_by, reason, status, case_id, resolved_at, created_at
            from contribution.dispute""";
    private static final String FLAG = """
            select id, contribution_id, kind, cast(detail as text), status, attestation_id, created_at
            from contribution.integrity_flag""";
    private static final TypeReference<Map<String, Object>> JSON_MAP = new TypeReference<>() {
    };

    private final EntityManager em;
    private final ObjectMapper json;

    @Inject
    public JpaAttestations(@PersistenceUnit("contribution") EntityManager em, ObjectMapper json) {
        this.em = em;
        this.json = json;
    }

    // ---------- attestations

    @Override
    public void add(Attestation a) {
        em.flush();
        update("update contribution.attestation set active = false where contribution_id = ?1 and active",
                a.contributionId());
        update("""
                        insert into contribution.attestation (id, contribution_id, version_number, verifier_id, decision,
                          level_granted, comment, verifier_basis, eligibility_snapshot, counts_for_skills, active,
                          created_at) values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, cast(?9 as jsonb), ?10, true, ?11)""",
                a.id(), a.contributionId(), a.versionNumber(), a.verifierId(), a.decision().name(),
                a.levelGranted() == null ? null : a.levelGranted().shortValue(), a.comment(), a.basis().name(),
                write(a.eligibilitySnapshot()), a.countsForSkills(), a.createdAt());
        for (int i = 0; i < a.confirmedSkillIds().size(); i++) {
            update("insert into contribution.attestation_skill (attestation_id, position, skill_id) values (?1, ?2, ?3)",
                    a.id(), i, a.confirmedSkillIds().get(i));
        }
    }

    @Override
    public Optional<Attestation> findById(UUID id) {
        return attestations(ATTESTATION + " where a.id = ?1", id).stream().findFirst();
    }

    @Override
    public Optional<Attestation> active(UUID contributionId) {
        return attestations(ATTESTATION + " where a.contribution_id = ?1 and a.active", contributionId).stream()
                .findFirst();
    }

    @Override
    public Map<UUID, Attestation> active(Collection<UUID> contributionIds) {
        Map<UUID, Attestation> out = new HashMap<>();
        if (!contributionIds.isEmpty()) {
            attestations(ATTESTATION + " where a.contribution_id in (?1) and a.active", contributionIds)
                    .forEach(a -> out.put(a.contributionId(), a));
        }
        return out;
    }

    @Override
    public int attestedSince(UUID verifierId, OffsetDateTime since) {
        return ((Number) query("""
                        select count(*) from contribution.attestation
                        where verifier_id = ?1 and decision = 'ATTEST' and created_at >= ?2""", verifierId, since)
                .getSingleResult()).intValue();
    }

    @Override
    public Reciprocity reciprocity(UUID verifierId, UUID contributorId, OffsetDateTime since) {
        String count = """
                select count(*) from contribution.attestation a join contribution.contribution c on c.id = a.contribution_id
                where a.verifier_id = ?1 and c.contributor_id = ?2 and a.decision = 'ATTEST' and a.created_at >= ?3""";
        int byVerifier = ((Number) query(count, verifierId, contributorId, since).getSingleResult()).intValue();
        int byContributor = ((Number) query(count, contributorId, verifierId, since).getSingleResult()).intValue();
        return new Reciprocity(byVerifier, byContributor);
    }

    @Override
    public void countForSkills(UUID attestationId) {
        update("update contribution.attestation set counts_for_skills = true where id = ?1", attestationId);
    }

    // ---------- disputes

    @Override
    public void add(Dispute d) {
        update("""
                        insert into contribution.dispute (id, contribution_id, raised_by, reason, status, case_id,
                          resolved_at, created_at) values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8)""",
                d.id(), d.contributionId(), d.raisedBy(), d.reason(), d.status().name(), d.caseId(), d.resolvedAt(),
                d.createdAt());
    }

    @Override
    public Optional<Dispute> findDispute(UUID id) {
        return disputes(DISPUTE + " where id = ?1", id).stream().findFirst();
    }

    @Override
    public Optional<Dispute> open(UUID contributionId) {
        return disputes(DISPUTE + " where contribution_id = ?1 and status = 'OPEN'", contributionId).stream()
                .findFirst();
    }

    @Override
    public void update(Dispute d) {
        update("update contribution.dispute set status = ?2, case_id = ?3, resolved_at = ?4 where id = ?1",
                d.id(), d.status().name(), d.caseId(), d.resolvedAt());
    }

    // ---------- integrity flags

    @Override
    public void add(IntegrityFlag f) {
        update("""
                        insert into contribution.integrity_flag (id, contribution_id, kind, detail, status, attestation_id,
                          created_at) values (?1, ?2, ?3, cast(?4 as jsonb), ?5, ?6, ?7)""",
                f.id(), f.contributionId(), f.kind().name(), write(f.detail()), f.status().name(), f.attestationId(),
                f.createdAt());
    }

    @Override
    public Optional<IntegrityFlag> findFlag(UUID id) {
        return flags(FLAG + " where id = ?1", id).stream().findFirst();
    }

    @Override
    public List<IntegrityFlag> list(IntegrityFlagStatus status, IntegrityFlagKind kind, UUID after, int max) {
        StringBuilder sql = new StringBuilder(FLAG).append(" where id > ?1");
        List<Object> params = new ArrayList<>(List.of(after == null ? JpaContributionRepository.MIN : after));
        if (status != null) {
            params.add(status.name());
            sql.append(" and status = ?").append(params.size());
        }
        if (kind != null) {
            params.add(kind.name());
            sql.append(" and kind = ?").append(params.size());
        }
        sql.append(" order by id limit ").append(max);
        return flags(sql.toString(), params.toArray());
    }

    @Override
    public Map<UUID, List<IntegrityFlag>> open(Collection<UUID> contributionIds) {
        Map<UUID, List<IntegrityFlag>> out = new HashMap<>();
        if (!contributionIds.isEmpty()) {
            flags(FLAG + " where contribution_id in (?1) and status = 'OPEN' order by id", contributionIds)
                    .forEach(f -> out.computeIfAbsent(f.contributionId(), k -> new ArrayList<>()).add(f));
        }
        return out;
    }

    @Override
    public void resolve(UUID flagId, IntegrityFlagStatus status, UUID resolvedBy, String comment, OffsetDateTime at) {
        update("""
                        update contribution.integrity_flag set status = ?2, resolved_by = ?3, resolution_comment = ?4,
                          resolved_at = ?5 where id = ?1""", flagId, status.name(), resolvedBy, comment, at);
    }

    // ---------- mapping

    private List<Attestation> attestations(String sql, Object... params) {
        List<Attestation> out = new ArrayList<>();
        for (Object row : query(sql, params).getResultList()) {
            Object[] r = (Object[]) row;
            List<UUID> skills = new ArrayList<>();
            if (r[11] != null && !r[11].toString().isEmpty()) {
                for (String s : r[11].toString().split(",")) {
                    skills.add(UUID.fromString(s));
                }
            }
            out.add(new Attestation(uuid(r[0]), uuid(r[1]), ((Number) r[2]).intValue(), uuid(r[3]),
                    AttestationDecision.valueOf((String) r[4]), skills,
                    r[5] == null ? null : ((Number) r[5]).intValue(), (String) r[6],
                    VerifierBasis.valueOf((String) r[7]), read((String) r[8]), (Boolean) r[9], time(r[10])));
        }
        return out;
    }

    private List<Dispute> disputes(String sql, Object... params) {
        List<Dispute> out = new ArrayList<>();
        for (Object row : query(sql, params).getResultList()) {
            Object[] r = (Object[]) row;
            out.add(new Dispute(uuid(r[0]), uuid(r[1]), uuid(r[2]), (String) r[3], DisputeStatus.valueOf((String) r[4]),
                    uuid(r[5]), time(r[6]), time(r[7])));
        }
        return out;
    }

    private List<IntegrityFlag> flags(String sql, Object... params) {
        List<IntegrityFlag> out = new ArrayList<>();
        for (Object row : query(sql, params).getResultList()) {
            Object[] r = (Object[]) row;
            out.add(new IntegrityFlag(uuid(r[0]), uuid(r[1]), IntegrityFlagKind.valueOf((String) r[2]),
                    read((String) r[3]), IntegrityFlagStatus.valueOf((String) r[4]), uuid(r[5]), time(r[6])));
        }
        return out;
    }

    private Query query(String sql, Object... params) {
        Query q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) {
            q.setParameter(i + 1, params[i]);
        }
        return q;
    }

    private void update(String sql, Object... params) {
        query(sql, params).executeUpdate();
    }

    private String write(Map<String, Object> value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Not JSON", e);
        }
    }

    private Map<String, Object> read(String value) {
        if (value == null) {
            return Map.of();
        }
        try {
            return json.readValue(value, JSON_MAP);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored JSON is unreadable", e);
        }
    }

    private static UUID uuid(Object v) {
        return v == null ? null : v instanceof UUID u ? u : UUID.fromString(v.toString());
    }

    static OffsetDateTime time(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof OffsetDateTime t) {
            return t;
        }
        if (v instanceof Instant i) {
            return i.atOffset(ZoneOffset.UTC);
        }
        if (v instanceof Timestamp ts) {
            return ts.toInstant().atOffset(ZoneOffset.UTC);
        }
        throw new IllegalStateException("Unexpected time type " + v.getClass());
    }
}
