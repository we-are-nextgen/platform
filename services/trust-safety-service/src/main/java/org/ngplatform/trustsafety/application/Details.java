package org.ngplatform.trustsafety.application;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** A case's details as a JSON object: name-value pairs, nulls left out, IDs as text. */
final class Details {

    private Details() {
    }

    static Map<String, Object> of(Object... pairs) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            Object v = pairs[i + 1];
            if (v != null) {
                out.put((String) pairs[i], v instanceof Number || v instanceof Boolean || v instanceof java.util.List<?>
                        ? v : v.toString());
            }
        }
        return Collections.unmodifiableMap(out);
    }
}
