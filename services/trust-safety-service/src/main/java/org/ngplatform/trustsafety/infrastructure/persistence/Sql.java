package org.ngplatform.trustsafety.infrastructure.persistence;

import jakarta.persistence.EntityManager;
import org.hibernate.query.NativeQuery;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/** Small helpers for the native SQL of this module. Values that may be null are bound with their type. */
final class Sql {

    private Sql() {
    }

    @SuppressWarnings("unchecked")
    static NativeQuery<Object> query(EntityManager em, String sql) {
        return em.createNativeQuery(sql).unwrap(NativeQuery.class);
    }

    static UUID uuid(Object v) {
        return v == null ? null : v instanceof UUID u ? u : UUID.fromString(v.toString());
    }

    static Long longOrNull(Object v) {
        return v == null ? null : ((Number) v).longValue();
    }

    static OffsetDateTime time(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof OffsetDateTime t) {
            return t;
        }
        if (v instanceof java.time.Instant i) {
            return i.atOffset(ZoneOffset.UTC);
        }
        if (v instanceof java.sql.Timestamp ts) {
            return ts.toInstant().atOffset(ZoneOffset.UTC);
        }
        throw new IllegalArgumentException("Not a time: " + v.getClass());
    }

    static int intOf(Object v) {
        return ((Number) v).intValue();
    }

    static long longOf(Object v) {
        return ((Number) v).longValue();
    }

    static byte[] bytes(Object v) {
        return (byte[]) v;
    }

    static java.time.LocalDate date(Object v) {
        if (v == null) {
            return null;
        }
        return v instanceof java.time.LocalDate d ? d : ((java.sql.Date) v).toLocalDate();
    }

    static String str(Object v) {
        return v == null ? null : v.toString();
    }
}
