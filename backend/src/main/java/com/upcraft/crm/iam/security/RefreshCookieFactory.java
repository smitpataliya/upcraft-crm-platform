package com.upcraft.crm.iam.security;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import com.upcraft.crm.iam.config.CrmSecurityProperties;

/**
 * Builds and reads the refresh-token cookie. The cookie is HttpOnly (scripts cannot read it),
 * Secure (https only; switchable off for local http), SameSite as configured (Strict by default)
 * and limited to the auth path, so the browser sends it nowhere else.
 */
@Component
@RequiredArgsConstructor
public class RefreshCookieFactory {

    private final CrmSecurityProperties crmSecurityProperties;

    /**
     * Creates the cookie that carries a new refresh token.
     *
     * @param refreshTokenValue the raw token
     * @return the cookie to add to the response
     */
    public ResponseCookie create(String refreshTokenValue) {
        return baseBuilder(refreshTokenValue)
                .maxAge(crmSecurityProperties.refreshTokenTtl())
                .build();
    }

    /**
     * Creates the cookie that tells the browser to delete the refresh token.
     *
     * @return an expired, empty cookie
     */
    public ResponseCookie createCleared() {
        return baseBuilder("").maxAge(Duration.ZERO).build();
    }

    /**
     * Reads the refresh token from the request cookies.
     *
     * @param request the incoming request
     * @return the token value, or empty when the cookie is missing or blank
     */
    public Optional<String> read(HttpServletRequest request) {
        Cookie[] requestCookies = request.getCookies();
        if (requestCookies == null) {
            return Optional.empty();
        }
        return Arrays.stream(requestCookies)
                .filter(requestCookie -> crmSecurityProperties.refreshCookieName().equals(requestCookie.getName()))
                .map(Cookie::getValue)
                .filter(cookieValue -> !cookieValue.isBlank())
                .findFirst();
    }

    /**
     * Applies the attributes every refresh cookie has.
     */
    private ResponseCookie.ResponseCookieBuilder baseBuilder(String cookieValue) {
        return ResponseCookie.from(crmSecurityProperties.refreshCookieName(), cookieValue)
                .httpOnly(true)
                .secure(crmSecurityProperties.refreshCookieSecure())
                .sameSite(crmSecurityProperties.refreshCookieSameSite())
                .path(crmSecurityProperties.refreshCookiePath());
    }
}
