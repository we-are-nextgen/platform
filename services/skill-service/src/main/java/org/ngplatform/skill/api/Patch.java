package org.ngplatform.skill.api;

import java.util.Collection;
import java.util.Map;

/**
 * The generated PATCH models start lists and maps empty, so an absent field and an empty one look the same: both
 * leave the value unchanged.
 */
final class Patch {

    private Patch() {
    }

    static <K, V> Map<K, V> orNull(Map<K, V> map) {
        return map == null || map.isEmpty() ? null : map;
    }

    static <T extends Collection<?>> T orNull(T list) {
        return list == null || list.isEmpty() ? null : list;
    }
}
