package com.upcraft.crm.common.util;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.UUID;

/**
 * Creates time-ordered UUIDs (version 7, RFC 9562) for ids that must be known before the row is written,
 * for example the id of a new business that is bound to the transaction before its first insert. Entities
 * that are saved normally get their id from Hibernate, which creates the same kind of value.
 */
public final class UuidV7Generator {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int RANDOM_BYTE_COUNT = 10;
    private static final int TIMESTAMP_SHIFT_BITS = 16;
    private static final long VERSION_7_MASK = 0x7000L;
    private static final long LOW_12_BITS_MASK = 0x0FFFL;
    private static final long VARIANT_MASK = 0x8000000000000000L;
    private static final long LOW_62_BITS_MASK = 0x3FFFFFFFFFFFFFFFL;
    private static final int BITS_PER_BYTE = 8;
    private static final int BYTE_MASK = 0xFF;

    private UuidV7Generator() {
    }

    /**
     * Creates a version 7 UUID whose first 48 bits are the given time in milliseconds.
     *
     * @param now the time to embed (use the application clock)
     * @return a new, random, time-ordered UUID
     */
    public static UUID generate(Instant now) {
        byte[] randomBytes = new byte[RANDOM_BYTE_COUNT];
        SECURE_RANDOM.nextBytes(randomBytes);
        long randomHigh = ((randomBytes[0] & BYTE_MASK) << BITS_PER_BYTE) | (randomBytes[1] & BYTE_MASK);
        long randomLow = 0L;
        for (int byteIndex = 2; byteIndex < RANDOM_BYTE_COUNT; byteIndex++) {
            randomLow = (randomLow << BITS_PER_BYTE) | (randomBytes[byteIndex] & BYTE_MASK);
        }
        long mostSignificantBits = (now.toEpochMilli() << TIMESTAMP_SHIFT_BITS)
                | VERSION_7_MASK | (randomHigh & LOW_12_BITS_MASK);
        long leastSignificantBits = VARIANT_MASK | (randomLow & LOW_62_BITS_MASK);
        return new UUID(mostSignificantBits, leastSignificantBits);
    }
}
