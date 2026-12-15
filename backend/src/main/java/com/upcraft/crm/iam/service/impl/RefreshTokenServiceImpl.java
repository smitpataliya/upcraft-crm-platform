package com.upcraft.crm.iam.service.impl;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.UnauthorizedException;
import com.upcraft.crm.iam.config.CrmSecurityProperties;
import com.upcraft.crm.iam.entity.RefreshTokenEntity;
import com.upcraft.crm.iam.model.RefreshSessionToken;
import com.upcraft.crm.iam.model.RotatedRefreshToken;
import com.upcraft.crm.iam.repository.RefreshTokenRepository;
import com.upcraft.crm.iam.security.SessionValidityCache;
import com.upcraft.crm.iam.service.RefreshTokenService;

/**
 * Refresh tokens are 256-bit random values. Only their SHA-256 hash is stored, so a database leak
 * does not give out usable tokens. Every use rotates the token; presenting a used or revoked token
 * revokes the whole family (AC-12).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenServiceImpl implements RefreshTokenService {

    private static final int TOKEN_LENGTH_BYTES = 32;
    private static final String HASH_ALGORITHM_NAME = "SHA-256";

    private final RefreshTokenRepository refreshTokenRepository;
    private final CrmSecurityProperties crmSecurityProperties;
    private final Clock applicationClock;
    private final SessionValidityCache sessionValidityCache;
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public RefreshSessionToken startSession(UUID userId, UUID activeTenantId) {
        UUID sessionId = UUID.randomUUID();
        Instant now = applicationClock.instant();
        Instant expiresAt = calculateExpiry(now, now);
        return new RefreshSessionToken(sessionId, createToken(userId, sessionId, activeTenantId, expiresAt));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public RotatedRefreshToken rotate(String presentedTokenValue) {
        return rotateToken(presentedTokenValue, false, null, null);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public RotatedRefreshToken rotateAndSelectTenant(String presentedTokenValue, UUID expectedUserId,
            UUID newActiveTenantId) {
        return rotateToken(presentedTokenValue, true, newActiveTenantId, expectedUserId);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public void revokeSession(String presentedTokenValue) {
        refreshTokenRepository.findByTokenHash(hashTokenValue(presentedTokenValue))
                .ifPresent(refreshTokenEntity -> revokeFamilyAndForget(refreshTokenEntity.getFamilyId(),
                        applicationClock.instant()));
    }

    /**
     * Revokes a whole session and drops it from the validity cache so its access tokens stop at once
     * on this server.
     */
    private void revokeFamilyAndForget(UUID familyId, Instant now) {
        refreshTokenRepository.revokeFamily(familyId, now);
        sessionValidityCache.forget(familyId);
    }

    /**
     * Shared rotation logic. The winner of a rotation is decided by the single UPDATE in markRotated,
     * so two parallel requests with the same token cannot both succeed.
     */
    private RotatedRefreshToken rotateToken(String presentedTokenValue, boolean replaceTenant, UUID newActiveTenantId,
            UUID requiredUserId) {
        Instant now = applicationClock.instant();
        RefreshTokenEntity storedToken = refreshTokenRepository.findByTokenHash(hashTokenValue(presentedTokenValue))
                .orElseThrow(() -> new UnauthorizedException(ErrorCode.INVALID_REFRESH_TOKEN, "Unknown refresh token"));
        UUID familyId = storedToken.getFamilyId();
        UUID userId = storedToken.getUserId();
        UUID tenantToKeep = replaceTenant ? newActiveTenantId : storedToken.getActiveTenantId();

        if (requiredUserId != null && !requiredUserId.equals(userId)) {
            // Someone else's cookie: refuse without touching that owner's session (they did nothing wrong).
            throw new UnauthorizedException(ErrorCode.INVALID_REFRESH_TOKEN,
                    "Refresh cookie belongs to another account than the access token userId=" + requiredUserId);
        }

        boolean isAlreadyUsed = storedToken.getRotatedAt() != null || storedToken.getRevokedAt() != null;
        if (isAlreadyUsed) {
            log.warn("Refresh token reuse detected, session revoked. userId={}, familyId={}", userId, familyId);
            revokeFamilyAndForget(familyId, now);
            throw new UnauthorizedException(ErrorCode.INVALID_REFRESH_TOKEN, "Refresh token reused");
        }
        if (!storedToken.getExpiresAt().isAfter(now)) {
            revokeFamilyAndForget(familyId, now);
            throw new UnauthorizedException(ErrorCode.INVALID_REFRESH_TOKEN, "Refresh token expired");
        }
        Instant familyStartedAt = refreshTokenRepository.findFamilyStartedAt(familyId);
        if (!familyStartedAt.plus(crmSecurityProperties.sessionAbsoluteLifetime()).isAfter(now)) {
            log.info("Session reached its absolute lifetime, session revoked. userId={}, familyId={}", userId, familyId);
            revokeFamilyAndForget(familyId, now);
            throw new UnauthorizedException(ErrorCode.INVALID_REFRESH_TOKEN, "Session reached its absolute lifetime");
        }
        if (refreshTokenRepository.markRotated(storedToken.getId(), now) != 1) {
            log.warn("Refresh token lost a rotation race, session revoked. userId={}, familyId={}", userId, familyId);
            revokeFamilyAndForget(familyId, now);
            throw new UnauthorizedException(ErrorCode.INVALID_REFRESH_TOKEN, "Refresh token already rotated");
        }
        String newTokenValue = createToken(userId, familyId, tenantToKeep, calculateExpiry(now, familyStartedAt));
        return new RotatedRefreshToken(userId, familyId, tenantToKeep, newTokenValue);
    }

    /**
     * A token lives for the refresh lifetime, but never past the session's absolute lifetime counted
     * from the first login, so renewing can not keep a session alive forever.
     */
    private Instant calculateExpiry(Instant now, Instant familyStartedAt) {
        Instant slidingExpiry = now.plus(crmSecurityProperties.refreshTokenTtl());
        Instant absoluteExpiry = familyStartedAt.plus(crmSecurityProperties.sessionAbsoluteLifetime());
        return slidingExpiry.isBefore(absoluteExpiry) ? slidingExpiry : absoluteExpiry;
    }

    /**
     * Creates and stores a new token in a family and returns its raw value (never stored).
     */
    private String createToken(UUID userId, UUID familyId, UUID activeTenantId, Instant expiresAt) {
        byte[] randomBytes = new byte[TOKEN_LENGTH_BYTES];
        secureRandom.nextBytes(randomBytes);
        String tokenValue = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        RefreshTokenEntity refreshTokenEntity = new RefreshTokenEntity();
        refreshTokenEntity.setUserId(userId);
        refreshTokenEntity.setFamilyId(familyId);
        refreshTokenEntity.setTokenHash(hashTokenValue(tokenValue));
        refreshTokenEntity.setActiveTenantId(activeTenantId);
        refreshTokenEntity.setExpiresAt(expiresAt);
        refreshTokenRepository.save(refreshTokenEntity);
        return tokenValue;
    }

    /**
     * Returns the lower-case hex SHA-256 of a token value.
     */
    private String hashTokenValue(String tokenValue) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance(HASH_ALGORITHM_NAME);
            return HexFormat.of().formatHex(messageDigest.digest(tokenValue.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException missingAlgorithm) {
            throw new IllegalStateException("SHA-256 is not available in this JVM", missingAlgorithm);
        }
    }
}
