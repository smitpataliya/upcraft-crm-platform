package com.upcraft.crm.iam.service.impl;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.ForbiddenException;
import com.upcraft.crm.common.exception.UnauthorizedException;
import com.upcraft.crm.iam.config.CrmSecurityProperties;
import com.upcraft.crm.iam.dto.request.LoginRequestDTO;
import com.upcraft.crm.iam.dto.response.AuthSessionResponseDTO;
import com.upcraft.crm.iam.dto.response.MeResponseDTO;
import com.upcraft.crm.iam.dto.response.TenantSummaryResponseDTO;
import com.upcraft.crm.iam.entity.AppUserEntity;
import com.upcraft.crm.iam.enums.AccountStatus;
import com.upcraft.crm.iam.mapper.IamMapper;
import com.upcraft.crm.iam.model.AuthenticatedSession;
import com.upcraft.crm.iam.model.IssuedAccessToken;
import com.upcraft.crm.iam.model.RefreshSessionToken;
import com.upcraft.crm.iam.model.RotatedRefreshToken;
import com.upcraft.crm.iam.repository.ActiveMembershipProjection;
import com.upcraft.crm.iam.repository.AppUserRepository;
import com.upcraft.crm.iam.repository.TenantMembershipRepository;
import com.upcraft.crm.iam.security.LoginAttemptLimiter;
import com.upcraft.crm.iam.security.PasswordHashGate;
import com.upcraft.crm.iam.service.AccessTokenService;
import com.upcraft.crm.iam.service.AuthService;
import com.upcraft.crm.iam.service.RefreshTokenService;

/**
 * Implements login, refresh, business choice and logout (contract: docs/plans/15-12-2026 -
 * upcraft-crm-platform_iam-login_plan.md). Every method that can refuse a caller keeps its database
 * changes (lockout counters, token revocation) by not rolling back on the auth exceptions.
 */
@Slf4j
@Service
public class AuthServiceImpl implements AuthService {

    private static final String BEARER_TOKEN_TYPE = "Bearer";
    private static final String TIMING_PADDING_PASSWORD = "timing-padding-value-never-a-real-password";

    private final AppUserRepository appUserRepository;
    private final TenantMembershipRepository tenantMembershipRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenService accessTokenService;
    private final RefreshTokenService refreshTokenService;
    private final CrmSecurityProperties crmSecurityProperties;
    private final IamMapper iamMapper;
    private final Clock applicationClock;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final PasswordHashGate passwordHashGate;
    private final TransactionTemplate readOnlyTransactionTemplate;
    private final TransactionTemplate writeTransactionTemplate;
    private final String timingPaddingHash;

    /**
     * Creates the service. Computes one throw-away hash so a login for an unknown email can spend
     * the same time as one for a known email.
     */
    public AuthServiceImpl(AppUserRepository appUserRepository, TenantMembershipRepository tenantMembershipRepository,
            PasswordEncoder passwordEncoder, AccessTokenService accessTokenService,
            RefreshTokenService refreshTokenService, CrmSecurityProperties crmSecurityProperties,
            IamMapper iamMapper, Clock applicationClock, LoginAttemptLimiter loginAttemptLimiter,
            PasswordHashGate passwordHashGate, PlatformTransactionManager platformTransactionManager) {
        this.appUserRepository = appUserRepository;
        this.tenantMembershipRepository = tenantMembershipRepository;
        this.passwordEncoder = passwordEncoder;
        this.accessTokenService = accessTokenService;
        this.refreshTokenService = refreshTokenService;
        this.crmSecurityProperties = crmSecurityProperties;
        this.iamMapper = iamMapper;
        this.applicationClock = applicationClock;
        this.loginAttemptLimiter = loginAttemptLimiter;
        this.passwordHashGate = passwordHashGate;
        this.readOnlyTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.readOnlyTransactionTemplate.setReadOnly(true);
        this.writeTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.timingPaddingHash = passwordEncoder.encode(TIMING_PADDING_PASSWORD);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public AuthenticatedSession login(LoginRequestDTO loginRequestDTO, String clientAddress) {
        Instant now = applicationClock.instant();
        String normalizedEmail = loginRequestDTO.email().trim().toLowerCase(Locale.ROOT);
        loginAttemptLimiter.assertAddressAllowed(clientAddress, now);

        Optional<AppUserEntity> foundUser = readOnlyTransactionTemplate.execute(
                transactionStatus -> appUserRepository.findByNormalizedEmail(normalizedEmail));
        if (foundUser.isEmpty()) {
            throw refuseWithoutAccount(loginRequestDTO.password(), clientAddress, normalizedEmail, now,
                    "Login for unknown email");
        }
        AppUserEntity appUserEntity = foundUser.get();
        boolean isRefusedBeforeCheck = isAccountBlocked(appUserEntity, now)
                || loginAttemptLimiter.isAccountLockedForAddress(clientAddress, normalizedEmail, now);
        if (isRefusedBeforeCheck) {
            throw refuseWithoutAccount(loginRequestDTO.password(), clientAddress, normalizedEmail, now,
                    "Login refused for blocked or locked-out userId=" + appUserEntity.getId());
        }
        if (!isPasswordCorrect(appUserEntity, loginRequestDTO.password())) {
            loginAttemptLimiter.recordFailure(clientAddress, normalizedEmail, now);
            writeTransactionTemplate.executeWithoutResult(transactionStatus -> appUserRepository.registerFailedLogin(
                    appUserEntity.getId(), crmSecurityProperties.accountLockFailureThreshold(),
                    now.plus(crmSecurityProperties.lockoutDuration()), now));
            throw new UnauthorizedException(ErrorCode.INVALID_CREDENTIALS,
                    "Wrong password for userId=" + appUserEntity.getId());
        }
        return completeLogin(appUserEntity, loginRequestDTO.password(), now);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(noRollbackFor = {UnauthorizedException.class, ForbiddenException.class})
    public AuthenticatedSession refresh(Optional<String> refreshTokenValue) {
        String presentedTokenValue = requireRefreshTokenValue(refreshTokenValue);
        RotatedRefreshToken rotatedToken = refreshTokenService.rotate(presentedTokenValue);
        AppUserEntity appUserEntity = appUserRepository.findById(rotatedToken.userId())
                .filter(foundUser -> foundUser.getAccountStatus() == AccountStatus.ACTIVE)
                .orElseThrow(() -> revokeAndRefuse(rotatedToken));
        List<ActiveMembershipProjection> activeMemberships =
                tenantMembershipRepository.findActiveMemberships(appUserEntity.getId());
        UUID chosenTenantId = resolveChosenTenant(rotatedToken.activeTenantId(), activeMemberships)
                .orElseThrow(() -> revokeAndRefuse(rotatedToken));
        return buildSession(appUserEntity.getId(), chosenTenantId, rotatedToken.sessionId(), activeMemberships,
                rotatedToken.newTokenValue());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(noRollbackFor = {UnauthorizedException.class, ForbiddenException.class})
    public AuthenticatedSession selectTenant(UUID userId, UUID tenantId, Optional<String> refreshTokenValue) {
        String presentedTokenValue = requireRefreshTokenValue(refreshTokenValue);
        List<ActiveMembershipProjection> activeMemberships = tenantMembershipRepository.findActiveMemberships(userId);
        boolean isMember = activeMemberships.stream()
                .anyMatch(activeMembership -> activeMembership.getTenantId().equals(tenantId));
        if (!isMember) {
            throw new ForbiddenException(ErrorCode.NOT_A_MEMBER,
                    "userId=" + userId + " tried to select tenantId=" + tenantId);
        }
        RotatedRefreshToken rotatedToken =
                refreshTokenService.rotateAndSelectTenant(presentedTokenValue, userId, tenantId);
        return buildSession(userId, tenantId, rotatedToken.sessionId(), activeMemberships,
                rotatedToken.newTokenValue());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public void logout(Optional<String> refreshTokenValue) {
        refreshTokenValue.ifPresent(refreshTokenService::revokeSession);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public MeResponseDTO getCurrentUser(UUID userId, UUID tenantId) {
        AppUserEntity appUserEntity = appUserRepository.findById(userId)
                .filter(foundUser -> foundUser.getAccountStatus() == AccountStatus.ACTIVE)
                .orElseThrow(() -> new UnauthorizedException(ErrorCode.UNAUTHENTICATED,
                        "Token for missing or inactive userId=" + userId));
        TenantSummaryResponseDTO tenantSummary = iamMapper
                .toTenantSummaries(tenantMembershipRepository.findActiveMemberships(userId)).stream()
                .filter(summary -> summary.id().equals(tenantId))
                .findFirst()
                .orElse(null);
        return iamMapper.toMeResponse(appUserEntity, tenantSummary);
    }

    /**
     * Counts the failure, spends the time of a password check on a made-up hash (so the answer takes
     * as long as for a known account), and builds the standard refusal.
     */
    private UnauthorizedException refuseWithoutAccount(String presentedPassword, String clientAddress,
            String normalizedEmail, Instant now, String logMessage) {
        loginAttemptLimiter.recordFailure(clientAddress, normalizedEmail, now);
        passwordHashGate.callBounded(() -> passwordEncoder.matches(presentedPassword, timingPaddingHash));
        return new UnauthorizedException(ErrorCode.INVALID_CREDENTIALS, logMessage);
    }

    /**
     * Runs after the password was proven correct. Prepares the replacement hash outside any
     * transaction, then does every database write in one short transaction. An account without any
     * business keeps its updated login counters and gets a 403.
     */
    private AuthenticatedSession completeLogin(AppUserEntity appUserEntity, String presentedPassword, Instant now) {
        String upgradedPasswordHash = passwordEncoder.upgradeEncoding(appUserEntity.getPasswordHash())
                ? passwordHashGate.callBounded(() -> passwordEncoder.encode(presentedPassword))
                : null;
        SignInOutcome signInOutcome = writeTransactionTemplate.execute(transactionStatus -> {
            if (upgradedPasswordHash != null) {
                appUserRepository.updatePasswordHash(appUserEntity.getId(), upgradedPasswordHash, now);
                log.info("Password hash upgraded. userId={}", appUserEntity.getId());
            }
            appUserRepository.registerSuccessfulLogin(appUserEntity.getId(), now);
            List<ActiveMembershipProjection> activeMemberships =
                    tenantMembershipRepository.findActiveMemberships(appUserEntity.getId());
            if (activeMemberships.isEmpty()) {
                return new SignInOutcome(activeMemberships, null, null);
            }
            UUID chosenTenantId = activeMemberships.size() == 1 ? activeMemberships.get(0).getTenantId() : null;
            return new SignInOutcome(activeMemberships, chosenTenantId,
                    refreshTokenService.startSession(appUserEntity.getId(), chosenTenantId));
        });
        if (signInOutcome.activeMemberships().isEmpty()) {
            throw new ForbiddenException(ErrorCode.NO_ACTIVE_BUSINESS,
                    "No active business for userId=" + appUserEntity.getId());
        }
        log.info("Login succeeded. userId={}, tenantId={}", appUserEntity.getId(), signInOutcome.chosenTenantId());
        RefreshSessionToken refreshSessionToken = signInOutcome.refreshSessionToken();
        return buildSession(appUserEntity.getId(), signInOutcome.chosenTenantId(), refreshSessionToken.sessionId(),
                signInOutcome.activeMemberships(), refreshSessionToken.tokenValue());
    }

    /**
     * An account cannot log in while it is locked out, or when it is not in the ACTIVE state.
     */
    private boolean isAccountBlocked(AppUserEntity appUserEntity, Instant now) {
        boolean isLockedOut = appUserEntity.getLockedUntil() != null && appUserEntity.getLockedUntil().isAfter(now);
        return isLockedOut || appUserEntity.getAccountStatus() != AccountStatus.ACTIVE;
    }

    /**
     * Compares the presented password with the stored hash; an account without a hash never matches
     * (the check is still done against padding so timing stays the same).
     */
    private boolean isPasswordCorrect(AppUserEntity appUserEntity, String presentedPassword) {
        String storedHash = appUserEntity.getPasswordHash() == null ? timingPaddingHash : appUserEntity.getPasswordHash();
        boolean isMatch = passwordHashGate.callBounded(() -> passwordEncoder.matches(presentedPassword, storedHash));
        return isMatch && appUserEntity.getPasswordHash() != null;
    }

    /**
     * Picks the business for a renewed session: the stored one if the user is still an active
     * member, or the only business they have; empty when no valid business remains.
     */
    private Optional<UUID> resolveChosenTenant(UUID storedTenantId, List<ActiveMembershipProjection> activeMemberships) {
        if (storedTenantId != null) {
            return activeMemberships.stream()
                    .map(ActiveMembershipProjection::getTenantId)
                    .filter(storedTenantId::equals)
                    .findFirst();
        }
        return activeMemberships.size() == 1
                ? Optional.of(activeMemberships.get(0).getTenantId())
                : Optional.empty();
    }

    /**
     * Builds the failure used when a session is no longer valid: the whole session is revoked.
     */
    private UnauthorizedException revokeAndRefuse(RotatedRefreshToken rotatedToken) {
        refreshTokenService.revokeSession(rotatedToken.newTokenValue());
        return new UnauthorizedException(ErrorCode.INVALID_REFRESH_TOKEN,
                "Session no longer valid for userId=" + rotatedToken.userId());
    }

    /**
     * Requires the cookie value; a missing cookie is treated like an invalid token.
     */
    private String requireRefreshTokenValue(Optional<String> refreshTokenValue) {
        return refreshTokenValue.orElseThrow(
                () -> new UnauthorizedException(ErrorCode.INVALID_REFRESH_TOKEN, "Refresh cookie missing"));
    }

    /**
     * Issues the access token and assembles the response body.
     */
    private AuthenticatedSession buildSession(UUID userId, UUID chosenTenantId, UUID sessionId,
            List<ActiveMembershipProjection> activeMemberships, String refreshTokenValue) {
        IssuedAccessToken issuedAccessToken = accessTokenService.issueAccessToken(userId, chosenTenantId, sessionId);
        List<TenantSummaryResponseDTO> tenantSummaries = iamMapper.toTenantSummaries(activeMemberships);
        TenantSummaryResponseDTO chosenTenant = tenantSummaries.stream()
                .filter(summary -> summary.id().equals(chosenTenantId))
                .findFirst()
                .orElse(null);
        boolean isSelectionRequired = chosenTenant == null && tenantSummaries.size() > 1;
        AuthSessionResponseDTO sessionResponse = new AuthSessionResponseDTO(issuedAccessToken.tokenValue(),
                BEARER_TOKEN_TYPE, issuedAccessToken.expiresInSeconds(), chosenTenant, tenantSummaries, isSelectionRequired);
        return new AuthenticatedSession(sessionResponse, refreshTokenValue);
    }

    /**
     * What the login transaction produced.
     *
     * @param activeMemberships the account's active businesses
     * @param chosenTenantId the business bound to the session, or null when the user must choose
     * @param refreshSessionToken the new session, or null when the account has no business
     */
    private record SignInOutcome(List<ActiveMembershipProjection> activeMemberships, UUID chosenTenantId,
            RefreshSessionToken refreshSessionToken) {
    }
}
