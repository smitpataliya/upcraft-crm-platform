package com.upcraft.crm.iam.service;

import java.util.UUID;

import com.upcraft.crm.common.exception.UnauthorizedException;
import com.upcraft.crm.iam.model.RefreshSessionToken;
import com.upcraft.crm.iam.model.RotatedRefreshToken;

/**
 * Lifecycle of refresh tokens: start a session, rotate on every use, revoke on reuse or logout.
 */
public interface RefreshTokenService {

    /**
     * Starts a new login session: creates a new token family and its first token. Writes one row.
     *
     * @param userId the account that signed in
     * @param activeTenantId the business chosen for the session, or null
     * @return the session id and the raw token to put in the cookie (only the token's hash is stored)
     */
    RefreshSessionToken startSession(UUID userId, UUID activeTenantId);

    /**
     * Exchanges a presented token for a new one in the same family, keeping the chosen business.
     * A token that was already used or revoked means theft or a replay, so the whole family is
     * revoked. Writes rows; the revocation is kept even though the call then fails.
     *
     * @param presentedTokenValue the token from the cookie
     * @return the account, the chosen business and the new token
     * @throws UnauthorizedException when the token is unknown, expired, used or revoked
     */
    RotatedRefreshToken rotate(String presentedTokenValue);

    /**
     * Same as {@link #rotate(String)} but binds the new token to another business (the user chose one).
     *
     * The token must belong to the expected account; a cookie of another account is refused without
     * touching that account's session.
     *
     * @param presentedTokenValue the token from the cookie
     * @param expectedUserId the account of the access token
     * @param newActiveTenantId the business to bind
     * @return the account, the chosen business and the new token
     * @throws UnauthorizedException when the token is unknown, expired, used, revoked or belongs to another account
     */
    RotatedRefreshToken rotateAndSelectTenant(String presentedTokenValue, UUID expectedUserId, UUID newActiveTenantId);

    /**
     * Ends a login session: revokes every token of the family the presented token belongs to. Does
     * nothing when the token is unknown, so logout never fails.
     *
     * @param presentedTokenValue the token from the cookie
     */
    void revokeSession(String presentedTokenValue);
}
