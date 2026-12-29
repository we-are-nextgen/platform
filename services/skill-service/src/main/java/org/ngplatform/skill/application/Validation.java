package org.ngplatform.skill.application;

import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.FieldError;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Checks the contract cannot express. English names are required at launch (D38). */
final class Validation {

    static final int MAX_NAME = 200;

    private Validation() {
    }

    static Map<String, String> names(String field, Map<String, String> names) {
        if (names == null || names.get("en") == null || names.get("en").isBlank()) {
            throw invalid(field, "REQUIRED", "An English name is required");
        }
        Map<String, String> out = new LinkedHashMap<>();
        names.forEach((locale, text) -> {
            if (text == null || text.isBlank() || text.strip().length() > MAX_NAME) {
                throw invalid(field + "." + locale, "INVALID", "Names are 1 to 200 characters");
            }
            out.put(locale.toLowerCase(Locale.ROOT), text.strip());
        });
        return out;
    }

    static List<String> aliases(List<String> aliases) {
        if (aliases == null) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (String a : aliases) {
            if (a == null || a.isBlank()) {
                throw invalid("aliases", "INVALID", "Aliases cannot be blank");
            }
            String alias = a.strip();
            if (out.stream().anyMatch(x -> x.equalsIgnoreCase(alias))) {
                throw invalid("aliases", "DUPLICATE", "Alias %s is listed twice".formatted(alias));
            }
            out.add(alias);
        }
        return out;
    }

    static RuntimeException invalid(String field, String code, String message) {
        return Errors.validation(List.of(new FieldError(field, code, message)));
    }
}
