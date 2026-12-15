package com.upcraft.crm.common.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Helpers for random secret tokens (invitation links): creation and the one-way hash that is stored in
 * the database instead of the token, so a database leak does not give out usable links.
 */
public final class TokenHasher {

    private static final String HASH_ALGORITHM_NAME = "SHA-256";
    private static final int TOKEN_LENGTH_BYTES = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private TokenHasher() {
    }

    /**
     * Creates a 256-bit random token, URL-safe Base64 without padding (43 characters).
     *
     * @return a new token that has never been stored anywhere
     */
    public static String generateToken() {
        byte[] tokenBytes = new byte[TOKEN_LENGTH_BYTES];
        SECURE_RANDOM.nextBytes(tokenBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
    }

    /**
     * Hashes a token with SHA-256 and returns the hash as lower-case hexadecimal (64 characters).
     *
     * @param tokenValue the token as the user holds it
     * @return the hash that is stored and looked up
     */
    public static String sha256Hex(String tokenValue) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance(HASH_ALGORITHM_NAME);
            return HexFormat.of().formatHex(messageDigest.digest(tokenValue.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException missingAlgorithm) {
            throw new IllegalStateException(HASH_ALGORITHM_NAME + " is required by the Java platform", missingAlgorithm);
        }
    }
}
