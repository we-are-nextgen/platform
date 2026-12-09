package org.ngplatform.platform.ids;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.UUID;

/**
 * Time-ordered UUID version 7 identifiers (RFC 9562), used for every aggregate (LLD 23 conventions).
 * Plain Java so the domain layer can use it.
 */
public final class Ids {

    private static final SecureRandom RANDOM = new SecureRandom();

    private Ids() {
    }

    public static UUID newId() {
        return newId(Clock.systemUTC().millis());
    }

    static UUID newId(long epochMillis) {
        byte[] random = new byte[10];
        RANDOM.nextBytes(random);
        long msb = (epochMillis & 0xFFFF_FFFF_FFFFL) << 16;          // 48-bit timestamp
        msb |= 0x7000L;                                               // version 7
        msb |= ((random[0] & 0x0FL) << 8) | (random[1] & 0xFFL);      // 12 random bits
        long lsb = 0x8000_0000_0000_0000L;                            // variant 10
        lsb |= (random[2] & 0x3FL) << 56;
        for (int i = 3; i < 10; i++) {
            lsb |= (random[i] & 0xFFL) << (8 * (9 - i));
        }
        return new UUID(msb, lsb);
    }
}
