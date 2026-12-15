package com.upcraft.crm.iam.service;

import java.util.UUID;

import com.upcraft.crm.iam.model.IssuedAccessToken;

/**
 * Creates signed access tokens.
 */
public interface AccessTokenService {

    /**
     * Signs a short-lived access token for a user. When a business is given the token carries it in
     * the {@code tid} claim, and every later request is bound to that business; without one the token
     * only works on the auth and "me" endpoints. The {@code sid} claim ties the token to its login
     * session so revoking the session stops the token. No database access, no side effects.
     *
     * @param userId the account the token is for (the {@code sub} claim)
     * @param tenantId the chosen business, or null when none is chosen yet
     * @param sessionId the login session (refresh token family)
     * @return the token text and its lifetime in seconds
     */
    IssuedAccessToken issueAccessToken(UUID userId, UUID tenantId, UUID sessionId);
}
