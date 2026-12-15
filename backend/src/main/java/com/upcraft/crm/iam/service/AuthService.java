package com.upcraft.crm.iam.service;

import java.util.Optional;
import java.util.UUID;

import com.upcraft.crm.common.exception.ForbiddenException;
import com.upcraft.crm.common.exception.TooManyRequestsException;
import com.upcraft.crm.common.exception.UnauthorizedException;
import com.upcraft.crm.iam.dto.request.LoginRequestDTO;
import com.upcraft.crm.iam.dto.response.MeResponseDTO;
import com.upcraft.crm.iam.model.AuthenticatedSession;

/**
 * Login, session renewal, business choice and logout. Failures are reported with the exceptions of
 * the common layer; this interface never builds HTTP responses.
 */
public interface AuthService {

    /**
     * Checks email and password and starts a session. Wrong password, unknown email, locked and
     * disabled accounts all fail the same way so nothing reveals which emails exist. Refuses an
     * address that guessed too often (429) before any hashing; locks one address out of one account
     * after the configured wrong passwords; locks the account itself only at the much higher
     * account-wide threshold; upgrades the stored hash when its algorithm is outdated; clears the
     * counters on success. No database transaction is open while the password is hashed. Writes to
     * app_user and refresh_token.
     *
     * @param loginRequestDTO email and password from the request
     * @param clientAddress the address the request came from, used only for throttling
     * @return the response body and the refresh token for the cookie
     * @throws UnauthorizedException on any credential failure
     * @throws ForbiddenException when the account has no active business
     * @throws TooManyRequestsException when the address is over its limit or the server is busy hashing
     */
    AuthenticatedSession login(LoginRequestDTO loginRequestDTO, String clientAddress);

    /**
     * Renews the session from the refresh token: rotates the token and issues a new access token.
     * The account and the chosen business must still be active.
     *
     * @param refreshTokenValue the token from the cookie, empty when the cookie was missing
     * @return the response body and the new refresh token
     * @throws UnauthorizedException when the token is missing, unknown, used, expired or the account is no longer active
     */
    AuthenticatedSession refresh(Optional<String> refreshTokenValue);

    /**
     * Binds the session to one of the user's businesses: checks the membership, rotates the refresh
     * token with the new business and issues a new access token carrying it.
     *
     * @param userId the signed-in account
     * @param tenantId the business to work in
     * @param refreshTokenValue the token from the cookie, empty when the cookie was missing
     * @return the response body and the new refresh token
     * @throws ForbiddenException when the user is not an active member
     * @throws UnauthorizedException when the refresh token is missing or invalid
     */
    AuthenticatedSession selectTenant(UUID userId, UUID tenantId, Optional<String> refreshTokenValue);

    /**
     * Ends the session by revoking the refresh token family. Never fails, even for an unknown or
     * missing token.
     *
     * @param refreshTokenValue the token from the cookie, empty when the cookie was missing
     */
    void logout(Optional<String> refreshTokenValue);

    /**
     * Returns the signed-in user's profile and the business the token is bound to.
     *
     * @param userId the signed-in account
     * @param tenantId the business in the token, or null
     * @return the profile
     * @throws UnauthorizedException when the account no longer exists or is not active
     */
    MeResponseDTO getCurrentUser(UUID userId, UUID tenantId);
}
