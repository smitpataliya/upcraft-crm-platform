package com.upcraft.crm.iam.model;

import com.upcraft.crm.iam.dto.response.AuthSessionResponseDTO;

/**
 * What the service hands the controller after a successful login, refresh or business choice: the
 * response body plus the refresh token the controller must put in the cookie.
 *
 * @param sessionResponse the JSON body
 * @param refreshTokenValue the refresh token for the cookie
 */
public record AuthenticatedSession(AuthSessionResponseDTO sessionResponse, String refreshTokenValue) {

    /**
     * Hides the tokens from log output.
     *
     * @return a text form without tokens
     */
    @Override
    public String toString() {
        return "AuthenticatedSession[tokens hidden]";
    }
}
