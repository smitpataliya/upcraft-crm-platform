package com.upcraft.crm.iam.model;

/**
 * A freshly signed access token.
 *
 * @param tokenValue the compact JWT text
 * @param expiresInSeconds seconds until it expires
 */
public record IssuedAccessToken(String tokenValue, long expiresInSeconds) {

    /**
     * Hides the token from log output.
     *
     * @return a text form without the token
     */
    @Override
    public String toString() {
        return "IssuedAccessToken[expiresInSeconds=" + expiresInSeconds + "]";
    }
}
