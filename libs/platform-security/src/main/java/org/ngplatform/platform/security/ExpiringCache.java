package org.ngplatform.platform.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A small time-limited, size-limited cache for the person context (LLD 4 and 13: 60 seconds per pod). Kept in the
 * library so it does not depend on the service's cache backend (Caffeine or Redis).
 */
final class ExpiringCache<K, V> {

    private record Entry<V>(V value, Instant expires) {
    }

    private final Map<K, Entry<V>> entries = new ConcurrentHashMap<>();
    private final Duration ttl;
    private final int maxSize;
    private final Clock clock;

    ExpiringCache(Duration ttl, int maxSize, Clock clock) {
        this.ttl = ttl;
        this.maxSize = maxSize;
        this.clock = clock;
    }

    Optional<V> get(K key) {
        Entry<V> e = entries.get(key);
        if (e == null) {
            return Optional.empty();
        }
        if (!e.expires().isAfter(clock.instant())) {
            entries.remove(key, e);
            return Optional.empty();
        }
        return Optional.of(e.value());
    }

    void put(K key, V value) {
        if (entries.size() >= maxSize) {
            evictExpiredOrOne();
        }
        entries.put(key, new Entry<>(value, clock.instant().plus(ttl)));
    }

    void invalidate(K key) {
        entries.remove(key);
    }

    int size() {
        return entries.size();
    }

    private void evictExpiredOrOne() {
        Instant now = clock.instant();
        entries.entrySet().removeIf(e -> !e.getValue().expires().isAfter(now));
        Iterator<K> keys = entries.keySet().iterator();
        while (entries.size() >= maxSize && keys.hasNext()) {
            keys.next();
            keys.remove();
        }
    }
}
