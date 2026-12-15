package com.upcraft.crm.iam.model;

import java.util.UUID;

/**
 * Result of exchanging a refresh token for a new one.
 *
 * @param userId the account the session belongs to
 * @param sessionId the login session (token family), carried into the new access token
 * @param activeTenantId the business chosen for the session, or null when none is chosen
 * @param newTokenValue the new refresh token to put in the cookie
 */
public record RotatedRefreshToken(UUID userId, UUID sessionId, UUID activeTenantId, String newTokenValue) {

    /**
     * Hides the token from log output.
     *
     * @return a text form without the token
     */
    @Override
    public String toString() {
        return "RotatedRefreshToken[userId=" + userId + ", sessionId=" + sessionId
                + ", activeTenantId=" + activeTenantId + "]";
    }
}
