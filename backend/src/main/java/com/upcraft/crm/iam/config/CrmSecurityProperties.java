package com.upcraft.crm.iam.config;

import java.time.Duration;
import java.util.List;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * All login and token settings in one place (workspace rule: no scattered values). Everything
 * secret comes from the environment; nothing here has a default for the signing secret.
 *
 * @param jwtSecret HMAC key for access tokens, at least 32 characters, from {@code CRM_JWT_SECRET}
 * @param jwtIssuer value of the token {@code iss} claim
 * @param jwtAudience value of the token {@code aud} claim
 * @param accessTokenTtl how long an access token is valid
 * @param refreshTokenTtl how long a refresh token (and its cookie) is valid
 * @param refreshCookieName name of the refresh cookie
 * @param refreshCookiePath path the browser sends the refresh cookie to
 * @param refreshCookieSecure true to send the cookie over https only; false only for local http
 * @param refreshCookieSameSite SameSite attribute of the refresh cookie
 * @param maxFailedLoginAttempts wrong passwords one client address may try on one account before that
 *         address is locked out of that account
 * @param lockoutDuration how long that lock, and an account-wide lock, lasts
 * @param accountLockFailureThreshold wrong passwords on one account, from all addresses together, before the
 *         whole account locks (a backstop against spread-out guessing; kept high so one attacker cannot use it
 *         to lock the owner out)
 * @param argon2MemoryKib Argon2id memory cost in KiB
 * @param argon2Iterations Argon2id iteration count
 * @param argon2Parallelism Argon2id lane count
 * @param allowedOrigins browser origins allowed by CORS; empty means no cross-origin calls
 * @param loginMaxFailuresPerAddress failed logins one client address may make per window before it is refused
 * @param loginFailureWindow length of that window
 * @param loginMaxTrackedAddresses most client addresses remembered at once (memory bound)
 * @param passwordHashConcurrency most password hashes running at the same time (memory and CPU bound)
 * @param passwordHashWaitTimeout how long a login may wait for a hashing slot before it gets 429
 * @param sessionValidityCacheTtl how long a "session is still valid" answer is reused; zero turns the cache off
 * @param sessionValidityCacheMaxEntries most sessions remembered at once (memory bound)
 * @param authRequestMaxBytes largest request body accepted on the public auth endpoints
 * @param sessionAbsoluteLifetime longest a login session may last in total, however often it is renewed
 * @param accessCacheTtl how long a member's page rights are reused before they are read again (ADR-0012, doc 10
 *         rule 10); a change made on this server applies at once, on another server after at most this time;
 *         zero turns the cache off
 * @param accessCacheMaxEntries most members whose page rights are remembered at once (memory bound)
 * @param maxRolesPerBusiness most roles one business may have, the system ADMIN role included (keeps the role list
 *         and the matrix screen bounded)
 */
@Validated
@ConfigurationProperties(prefix = "crm.security")
public record CrmSecurityProperties(
        @NotBlank @Size(min = 32) String jwtSecret,
        @NotBlank @DefaultValue("upcraft-crm") String jwtIssuer,
        @NotBlank @DefaultValue("upcraft-crm-web") String jwtAudience,
        @NotNull @DefaultValue("15m") Duration accessTokenTtl,
        @NotNull @DefaultValue("14d") Duration refreshTokenTtl,
        @NotBlank @DefaultValue("crm_refresh") String refreshCookieName,
        @NotBlank @DefaultValue("/api/v1/auth") String refreshCookiePath,
        @DefaultValue("true") boolean refreshCookieSecure,
        @NotBlank @DefaultValue("Strict") String refreshCookieSameSite,
        @Min(1) @DefaultValue("5") int maxFailedLoginAttempts,
        @NotNull @DefaultValue("15m") Duration lockoutDuration,
        @Min(1) @DefaultValue("30") int accountLockFailureThreshold,
        @Min(8192) @DefaultValue("19456") int argon2MemoryKib,
        @Min(1) @DefaultValue("2") int argon2Iterations,
        @Min(1) @DefaultValue("1") int argon2Parallelism,
        @NotNull @DefaultValue List<String> allowedOrigins,
        @Min(1) @DefaultValue("10") int loginMaxFailuresPerAddress,
        @NotNull @DefaultValue("15m") Duration loginFailureWindow,
        @Min(100) @DefaultValue("10000") int loginMaxTrackedAddresses,
        @Min(1) @DefaultValue("4") int passwordHashConcurrency,
        @NotNull @DefaultValue("500ms") Duration passwordHashWaitTimeout,
        @NotNull @DefaultValue("15s") Duration sessionValidityCacheTtl,
        @Min(100) @DefaultValue("10000") int sessionValidityCacheMaxEntries,
        @Min(256) @DefaultValue("4096") int authRequestMaxBytes,
        @NotNull @DefaultValue("30d") Duration sessionAbsoluteLifetime,
        @NotNull @DefaultValue("15s") Duration accessCacheTtl,
        @Min(100) @DefaultValue("10000") int accessCacheMaxEntries,
        @Min(2) @DefaultValue("50") int maxRolesPerBusiness) {
}
