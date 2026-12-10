package org.ngplatform.platform.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RemoteContextTest {

    @Test
    void mapsTheContractShape() {
        UUID org = UUID.randomUUID();
        var dto = new ProfileContextClient.PersonContextDto(UUID.randomUUID(), "sub", "ACTIVE", "en",
                List.of(new ProfileContextClient.ConsentDto("PUBLIC_PROFILE", true),
                        new ProfileContextClient.ConsentDto("PRODUCT_EMAIL", false)),
                List.of(new ProfileContextClient.OrganisationAccessDto(org, "OWNER", "FUNDED", true)));
        PersonContext c = RemotePersonContextProvider.toContext(dto);
        assertTrue(c.hasConsent("PUBLIC_PROFILE"));
        assertFalse(c.hasConsent("PRODUCT_EMAIL"));
        assertTrue(c.hasOrgRole(org, "OWNER"));
        assertTrue(c.organisation(org).orElseThrow().vetted());
    }

    @Test
    void cacheExpiresAndStaysBounded() {
        MutableClock clock = new MutableClock();
        ExpiringCache<String, String> cache = new ExpiringCache<>(Duration.ofSeconds(60), 2, clock);
        cache.put("a", "1");
        assertEquals("1", cache.get("a").orElseThrow());
        clock.advance(Duration.ofSeconds(61));
        assertTrue(cache.get("a").isEmpty());
        cache.put("b", "2");
        cache.put("c", "3");
        cache.put("d", "4");
        assertTrue(cache.size() <= 2);
    }

    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-10T10:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
