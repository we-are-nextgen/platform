package org.ngplatform.skill.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Map;

/** Locale-to-text maps stored as jsonb. */
final class Json {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<Map<String, String>> NAMES = new TypeReference<>() {
    };

    private Json() {
    }

    static String write(Map<String, String> names) {
        try {
            return MAPPER.writeValueAsString(names);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    static Map<String, String> names(Object json) {
        try {
            return json == null ? Map.of() : MAPPER.readValue(json.toString(), NAMES);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unreadable names: " + json, e);
        }
    }

    /** A LIKE pattern for text anywhere in the value, with LIKE's own characters escaped. */
    static String contains(String text) {
        return "%" + text.toLowerCase(java.util.Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%")
                .replace("_", "\\_") + "%";
    }
}
