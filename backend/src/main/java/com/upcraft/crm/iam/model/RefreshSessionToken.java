package com.upcraft.crm.iam.model;

import java.util.UUID;

/**
 * A freshly started login session.
 *
 * @param sessionId identifies the login session (the refresh token family); goes into the access token
 * @param tokenValue the raw refresh token for the cookie
 */
public record RefreshSessionToken(UUID sessionId, String tokenValue) {

    /**
     * Hides the token from log output.
     *
     * @return a text form without the token
     */
    @Override
    public String toString() {
        return "RefreshSessionToken[sessionId=" + sessionId + "]";
    }
}
