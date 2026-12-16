package com.upcraft.crm.iam.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.upcraft.crm.iam.access.AnyAuthenticated;
import com.upcraft.crm.iam.access.PublicEndpoint;
import com.upcraft.crm.iam.dto.request.LoginRequestDTO;
import com.upcraft.crm.iam.dto.request.SelectTenantRequestDTO;
import com.upcraft.crm.iam.dto.response.AuthSessionResponseDTO;
import com.upcraft.crm.iam.model.AuthenticatedSession;
import com.upcraft.crm.iam.security.AuthenticatedUser;
import com.upcraft.crm.iam.security.CurrentUserResolver;
import com.upcraft.crm.iam.security.RefreshCookieFactory;
import com.upcraft.crm.iam.service.AuthService;

/**
 * HTTP entry points for login, session renewal, business choice and logout. Only translates
 * between HTTP and {@link AuthService}: reads the refresh cookie, writes the new one, never keeps
 * logic of its own. Responses are never cached.
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication")
public class AuthController {

    private final AuthService authService;
    private final RefreshCookieFactory refreshCookieFactory;
    private final CurrentUserResolver currentUserResolver;

    /**
     * Signs a user in with email and password.
     *
     * @param loginRequestDTO the credentials
     * @param request the request; its remote address is used for throttling (behind a proxy the server
     *         must be configured to resolve the real client address)
     * @return 200 with the access token in the body and the refresh token in an HttpOnly cookie
     */
    @PostMapping("/login")
    @PublicEndpoint
    @Operation(summary = "Sign in with email and password")
    public ResponseEntity<AuthSessionResponseDTO> login(@Valid @RequestBody LoginRequestDTO loginRequestDTO,
            HttpServletRequest request) {
        return respondWithSession(authService.login(loginRequestDTO, request.getRemoteAddr()));
    }

    /**
     * Renews the session using the refresh cookie (rotates the cookie).
     *
     * @param request the request carrying the refresh cookie
     * @return 200 with a new access token and a new refresh cookie
     */
    @PostMapping("/refresh")
    @PublicEndpoint
    @Operation(summary = "Renew the session from the refresh cookie")
    public ResponseEntity<AuthSessionResponseDTO> refresh(HttpServletRequest request) {
        return respondWithSession(authService.refresh(refreshCookieFactory.read(request)));
    }

    /**
     * Chooses the business to work in (for users who belong to several).
     *
     * @param selectTenantRequestDTO the chosen business
     * @param request the request carrying the refresh cookie
     * @return 200 with an access token bound to that business and a new refresh cookie
     */
    @PostMapping("/select-tenant")
    @AnyAuthenticated
    @Operation(summary = "Choose the business to work in")
    public ResponseEntity<AuthSessionResponseDTO> selectTenant(
            @Valid @RequestBody SelectTenantRequestDTO selectTenantRequestDTO, HttpServletRequest request) {
        AuthenticatedUser authenticatedUser = currentUserResolver.requireCurrentUser();
        return respondWithSession(authService.selectTenant(
                authenticatedUser.userId(), selectTenantRequestDTO.tenantId(), refreshCookieFactory.read(request)));
    }

    /**
     * Ends the session and clears the refresh cookie. Never fails.
     *
     * @param request the request carrying the refresh cookie
     * @return 204 with an expired cookie
     */
    @PostMapping("/logout")
    @PublicEndpoint
    @Operation(summary = "End the session")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        authService.logout(refreshCookieFactory.read(request));
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshCookieFactory.createCleared().toString())
                .cacheControl(CacheControl.noStore())
                .build();
    }

    /**
     * Builds the 200 response: JSON body, new refresh cookie, no caching.
     */
    private ResponseEntity<AuthSessionResponseDTO> respondWithSession(AuthenticatedSession authenticatedSession) {
        ResponseCookie refreshCookie = refreshCookieFactory.create(authenticatedSession.refreshTokenValue());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie.toString())
                .cacheControl(CacheControl.noStore())
                .body(authenticatedSession.sessionResponse());
    }
}
