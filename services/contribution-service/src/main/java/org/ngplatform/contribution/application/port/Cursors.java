package org.ngplatform.contribution.application.port;

import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.FieldError;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/**
 * Opaque keyset cursors. IDs are UUID version 7, so ordering by ID is ordering by creation time; the cursor
 * is the last ID of the previous page, base64url-encoded.
 */
public final class Cursors {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;

    private Cursors() {
    }

    public static String encode(UUID lastId) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(lastId.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** The ID after which the page starts, or null for the first page. */
    public static UUID decode(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            throw Errors.validation(List.of(new FieldError("cursor", "INVALID", "Unknown cursor")));
        }
    }

    public static int limit(Integer requested) {
        if (requested == null) {
            return DEFAULT_LIMIT;
        }
        return Math.max(1, Math.min(MAX_LIMIT, requested));
    }

    /** Builds a page from up to limit + 1 rows: the extra row only says that a next page exists. */
    public static <T> Page<T> page(List<T> rows, int limit, java.util.function.Function<T, UUID> idOf) {
        if (rows.size() <= limit) {
            return new Page<>(rows, null);
        }
        List<T> items = rows.subList(0, limit);
        return new Page<>(List.copyOf(items), encode(idOf.apply(items.get(limit - 1))));
    }
}
